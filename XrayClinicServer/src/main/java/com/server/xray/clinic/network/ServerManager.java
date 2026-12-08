package com.server.xray.clinic.network;

import com.server.xray.clinic.database.DatabaseManager;
import com.server.xray.clinic.database.dao.PatientDAO;
import com.server.xray.clinic.database.dao.VisitDAO;
import com.server.xray.clinic.database.dao.XrayImageDAO;
import com.server.xray.clinic.database.dao.ImageTypeDAO;
import com.server.xray.clinic.database.dao.DoctorCenterDAO;
import com.server.xray.clinic.database.dao.LookupDAO;
import com.server.xray.clinic.database.dao.ReportTemplateDAO;
import com.server.xray.clinic.models.Patient;
import com.server.xray.clinic.models.Visit;
import com.server.xray.clinic.models.XrayImage;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.*;
import java.net.*;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class ServerManager {
    private static ServerManager instance;
    private ServerSocket serverSocket;
    private ExecutorService threadPool;
    /** خيط واحد لبثّ الإشعارات، حتى لا تُكتب المقابس من خيط الواجهة. */
    private ExecutorService broadcastExecutor;
    private Map<String, ClientHandler> activeClients;
    private volatile boolean isRunning = false;
    private int serverPort = 9999;
    private volatile String lastStartError = null;
    
    // Database
    private DatabaseManager dbManager;
    private PatientDAO patientDAO;
    private VisitDAO visitDAO;
    private XrayImageDAO xrayImageDAO;
    private ImageTypeDAO imageTypeDAO;
    private DoctorCenterDAO doctorCenterDAO;
    private Map<String, LookupDAO> lookups;
    private ReportTemplateDAO reportTemplateDAO;
    private com.server.xray.clinic.database.BackupManager backupManager;

    // Gson
    private Gson gson;
    
    // Callbacks
    private Consumer<String> logCallback;
    private Consumer<Integer> clientCountCallback;
    
    // مستمعون محليون للبيانات (واجهة السيرفر)
    private final java.util.List<Consumer<String>> localDataListeners =
        new java.util.concurrent.CopyOnWriteArrayList<>();

    // قفل لمنع التضارب
    private final Object databaseLock = new Object();
    
    private ServerManager() {
        threadPool = Executors.newCachedThreadPool();
        broadcastExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "xrayclinic-broadcast");
            t.setDaemon(true);
            return t;
        });
        activeClients = new ConcurrentHashMap<>();
        gson = new GsonBuilder()
            .setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS")
            .create();
        initDatabase();
    }
    
    private void initDatabase() {
        dbManager = new DatabaseManager();
        patientDAO = new PatientDAO(dbManager.getConnection());
        visitDAO = new VisitDAO(dbManager.getConnection());
        xrayImageDAO = new XrayImageDAO(dbManager.getConnection());
        imageTypeDAO = new ImageTypeDAO(dbManager.getConnection());
        doctorCenterDAO = new DoctorCenterDAO(dbManager.getConnection());
        lookups = new HashMap<>();
        lookups.put("image_type", new LookupDAO(dbManager.getConnection(), "image_types"));
        lookups.put("doctor_center", new LookupDAO(dbManager.getConnection(), "doctors_centers"));
        lookups.put("device", new LookupDAO(dbManager.getConnection(), "devices"));
        lookups.put("supervisor", new LookupDAO(dbManager.getConnection(), "supervisors"));
        reportTemplateDAO = new ReportTemplateDAO(dbManager.getConnection());
        try {
            reportTemplateDAO.seedIfEmpty();
            lookups.get("device").seedIfEmpty(java.util.Arrays.asList("\u062C\u0647\u0627\u0632 1", "\u062C\u0647\u0627\u0632 2", "\u062C\u0647\u0627\u0632 3"));
            lookups.get("supervisor").seedIfEmpty(java.util.Arrays.asList("Guest", "\u0645\u0634\u0631\u0641 1", "\u0645\u0634\u0631\u0641 2", "\u0645\u0634\u0631\u0641 3"));
        } catch (SQLException e) { /* seed ignored */ }

        backupManager = new com.server.xray.clinic.database.BackupManager(
            dbManager.getConnection(), databaseLock, dbManager.getDataDir());
        backupManager.start();
    }

    public static com.server.xray.clinic.database.BackupManager getBackupManager() {
        return getInstance().backupManager;
    }
    
    public static synchronized ServerManager getInstance() {
        if (instance == null) {
            instance = new ServerManager();
        }
        return instance;
    }

    /**
     * يترجِم انتهاك الفهرس الفريد لرقم المريض إلى رسالة مفهومة.
     *
     * الفحص المسبق في الواجهة يمسك الحالات العادية، لكن جهازي العيادة قد
     * يحفظان نفس الرقم بين الفحص والإدراج. عندها ترفض القاعدة الثاني،
     * ولولا هذه الترجمة لظهرت للموظفة رسالة SQLite الإنجليزية خامة.
     */
    private static SQLException duplicateNumberOr(SQLException cause, String number) {
        String text = cause.getMessage() == null ? "" : cause.getMessage();
        if (text.contains("patient_number")) {
            return new SQLException("رقم المريض "
                + (number == null ? "" : number.trim())
                + " مستخدَم لمريض آخر. اختر رقماً غيره.", cause);
        }
        return cause;
    }

    public static PatientDAO getPatientDAO() {
        return getInstance().patientDAO;
    }

    public static VisitDAO getVisitDAO() {
        return getInstance().visitDAO;
    }

    public static XrayImageDAO getXrayImageDAO() {
        return getInstance().xrayImageDAO;
    }

    public static ImageTypeDAO getImageTypeDAO() {
        return getInstance().imageTypeDAO;
    }

    public static DoctorCenterDAO getDoctorCenterDAO() {
        return getInstance().doctorCenterDAO;
    }

    public static LookupDAO getLookupDAO(String category) {
        LookupDAO d = getInstance().lookups.get(category);
        if (d == null) throw new IllegalArgumentException("Unknown lookup: " + category);
        return d;
    }

    public static ReportTemplateDAO getReportTemplateDAO() {
        return getInstance().reportTemplateDAO;
    }

    public static Object getDatabaseLock() {
        return getInstance().databaseLock;
    }

    /** عمل على قاعدة البيانات يُنفَّذ داخل معاملة. */
    public interface DatabaseWork {
        void run() throws SQLException;
    }

    /**
     * ينفّذ عدة عمليات كتابة في معاملة واحدة.
     *
     * الاتصال يعمل بـ autoCommit، فكل INSERT معاملة مستقلة تُجبر WAL على fsync.
     * بذر قوائم الأنواع والأطباء وحده ٢٨٦ إدخالاً — أي ٢٨٦ fsync على قرص ويندوز 7
     * البطيء، وهو ما كان يُجمّد فتح نافذة الصور أول مرة لعشر ثوانٍ أو أكثر.
     *
     * يجب استدعاؤها والمتصل ممسك بـ {@link #getDatabaseLock()}.
     */
    public static void inTransaction(DatabaseWork work) throws SQLException {
        Connection conn = getInstance().dbManager.getConnection();
        boolean previousAutoCommit = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
            work.run();
            conn.commit();
        } catch (Exception e) {
            // أي استثناء لا SQLException وحده: NullPointerException من بيانات تالفة
            // كان يفلت، ثم يُثبّت setAutoCommit(true) في finally ما أُنجز جزئياً
            conn.rollback();
            throw e instanceof SQLException ? (SQLException) e : new SQLException(e);
        } finally {
            conn.setAutoCommit(previousAutoCommit);
        }
    }

    /**
     * يُدرج صورة في الزيارة المناسبة لنوعها، ضمن معاملة واحدة.
     *
     * بدون المعاملة تُثبَّت الزيارة المنفصلة أولاً، فإن فشل إدراج الصورة بعدها
     * (قرص ممتلئ، قفل، انقطاع) بقيت زيارة فارغة في سجلّ المريض إلى الأبد.
     *
     * يجب استدعاؤها والمتصل ممسك بـ {@link #getDatabaseLock()}.
     */
    public static XrayImage addXrayInResolvedVisit(XrayImage image) throws SQLException {
        if (image == null) throw new SQLException("بيانات الصورة غير صالحة");
        ServerManager sm = getInstance();
        Connection conn = sm.dbManager.getConnection();
        boolean previousAutoCommit = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
            int target = sm.visitDAO.resolveVisitForImageType(image.getVisitId(), image.getImageName());
            image.setVisitId(target);
            int id = sm.xrayImageDAO.insert(image);
            if (id <= 0) {
                throw new SQLException("فشل إدراج الصورة");
            }
            image.setId(id);
            conn.commit();
            return image;
        } catch (Exception e) {
            // أي استثناء لا SQLException وحده: NullPointerException من بيانات تالفة
            // كان يفلت، ثم يُثبّت setAutoCommit(true) في finally ما أُنجز جزئياً
            conn.rollback();
            throw e instanceof SQLException ? (SQLException) e : new SQLException(e);
        } finally {
            conn.setAutoCommit(previousAutoCommit);
        }
    }

    /**
     * يحدّث صورة، وينقلها إلى زيارة أخرى إن استلزم نوعها الجديد ذلك — في معاملة واحدة.
     *
     * بدون هذا كان تصحيح نوع صورة من «ركبة» إلى «بلعوم أنفي» يترك نوعين في زيارة
     * واحدة، وجدول visits يحمل تقريراً واحداً فقط، فيدهس التقرير الثاني الأول.
     *
     * يجب استدعاؤها والمتصل ممسك بـ {@link #getDatabaseLock()}.
     */
    public static int updateXrayInResolvedVisit(XrayImage image) throws SQLException {
        if (image == null) throw new SQLException("بيانات الصورة غير صالحة");
        ServerManager sm = getInstance();
        Connection conn = sm.dbManager.getConnection();
        boolean previousAutoCommit = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
            int currentVisit = sm.xrayImageDAO.getVisitIdOf(image.getId());
            if (currentVisit < 0) currentVisit = image.getVisitId();

            sm.xrayImageDAO.update(image);
            int target = sm.visitDAO.resolveVisitForImageType(
                    currentVisit, image.getImageName(), image.getId());
            if (target != currentVisit) {
                sm.xrayImageDAO.moveToVisit(image.getId(), target);
            }
            conn.commit();
            return target;
        } catch (Exception e) {
            // أي استثناء لا SQLException وحده: NullPointerException من بيانات تالفة
            // كان يفلت، ثم يُثبّت setAutoCommit(true) في finally ما أُنجز جزئياً
            conn.rollback();
            throw e instanceof SQLException ? (SQLException) e : new SQLException(e);
        } finally {
            conn.setAutoCommit(previousAutoCommit);
        }
    }

    public static void addLocalDataListener(Consumer<String> listener) {
        getInstance().localDataListeners.add(listener);
    }

    private void fireLocalDataChanged(String type) {
        for (Consumer<String> l : localDataListeners) {
            try { l.accept(type); } catch (Exception ignored) {}
        }
    }

    public int getServerPort() {
        return serverPort;
    }
    
    public void setLogCallback(Consumer<String> callback) {
        this.logCallback = callback;
    }
    
    public void setClientCountCallback(Consumer<Integer> callback) {
        this.clientCountCallback = callback;
    }
    
    private void log(String message) {
        if (logCallback != null) {
            logCallback.accept(message);
        }
        System.out.println("[SERVER] " + message);
    }
    
    private void notifyClientCount() {
        if (clientCountCallback != null) {
            clientCountCallback.accept(activeClients.size());
        }
    }
    
    /**
     * تُستدعى من واجهة السيرفر بعد أي عملية كتابة محلية،
     * حتى تصل إشعارات NOTIFY_DATA_CHANGED لجميع العملاء المتصلين.
     */
    /**
     * تُستدعى من مستمعي أزرار الواجهة، أي على خيط الواجهة.
     *
     * البثّ كتابة على مقابس بلا مهلة إرسال: عميل متوقف يملأ مخزن الإرسال فتتوقف
     * الكتابة إلى الأبد وتتجمّد نافذة السيرفر عند كل حفظ. لذلك يجري البثّ على خيط
     * مستقل، ويبقى تحديث واجهة السيرفر نفسها فورياً.
     */
    public static void notifyDataChanged(String dataType) {
        ServerManager sm = getInstance();
        sm.broadcastExecutor.submit(() -> sm.broadcastToAllClients(dataType, null));
        sm.fireLocalDataChanged(dataType);
    }

    private void broadcastToAllClients(String dataType, String excludeClientKey) {
        MessageProtocol notification = new MessageProtocol(MessageProtocol.CMD_NOTIFY_DATA_CHANGED, dataType);
        String json = notification.toJson();
        for (Map.Entry<String, ClientHandler> entry : activeClients.entrySet()) {
            if (entry.getKey().equals(excludeClientKey)) continue;
            try {
                entry.getValue().sendMessage(json);
            } catch (Exception e) {
                // عميل واحد متعثّر يجب ألا يمنع الإشعار عن البقية
                log("[WARN] تعذّر إشعار العميل: " + entry.getKey());
            }
        }
    }
    
    // ============ تشغيل وإيقاف السيرفر ============
    
    public boolean startServer(int port) {
        try {
            serverSocket = new ServerSocket(port);
            serverPort = port;
            isRunning = true;
            lastStartError = null;

            // خارج الـ EDT: netsh قد يستغرق ثوانيَ على ويندوز 7 وكان يُجمّد الواجهة
            final int fwPort = port;
            Thread fw = new Thread(() -> addFirewallRule(fwPort), "xrayclinic-firewall");
            fw.setDaemon(true);
            fw.start();
            threadPool.submit(this::acceptConnections);
            log("[OK] السيرفر يعمل على المنفذ: " + port);
            log("[INFO] IP السيرفر: " + getLocalIP());
            return true;

        } catch (BindException e) {
            lastStartError = "المنفذ " + port + " مشغول. غالباً التطبيق يعمل مسبقاً على هذا الجهاز.";
            log("[ERROR] " + lastStartError);
            return false;
        } catch (IOException e) {
            lastStartError = "فشل تشغيل السيرفر: " + e.getMessage();
            log("[ERROR] " + lastStartError);
            return false;
        }
    }

    /**
     * يفتح المنفذ في جدار الحماية — مرة واحدة فقط.
     *
     * netsh add rule ليست idempotent: ويندوز يسمح بقواعد كثيرة بنفس الاسم، وكانت
     * تُضاف قاعدتان جديدتان عند كل تشغيل. بعد شهر من الاستخدام اليومي تتراكم عشرات
     * القواعد المكرّرة ويصبح كل استدعاء لـ netsh أبطأ.
     */
    private void addFirewallRule(int port) {
        String ruleNameIn = "XrayClinicServer-In-" + port;
        String ruleNameOut = "XrayClinicServer-Out-" + port;
        try {
            boolean okIn = ensureFirewallRule(ruleNameIn, "in", port);
            boolean okOut = ensureFirewallRule(ruleNameOut, "out", port);
            if (okIn && okOut) {
                log("[OK] المنفذ " + port + " مفتوح في جدار الحماية (in + out)");
            } else {
                log("[WARN] تعذر فتح المنفذ في جدار الحماية - قد تحتاج تشغيل البرنامج كمسؤول");
            }
        } catch (Exception e) {
            log("[WARN] تعذر تعديل جدار الحماية: " + e.getMessage());
        }
    }

    private boolean ensureFirewallRule(String ruleName, String direction, int port)
            throws IOException, InterruptedException {
        if (firewallRuleExists(ruleName)) {
            return true;
        }
        return runNetsh("advfirewall", "firewall", "add", "rule",
            "name=" + ruleName,
            "dir=" + direction, "action=allow", "protocol=tcp",
            "localport=" + port, "enable=yes") == 0;
    }

    private boolean firewallRuleExists(String ruleName) throws IOException, InterruptedException {
        return runNetsh("advfirewall", "firewall", "show", "rule",
                        "name=" + ruleName) == 0;
    }

    /** ينفّذ netsh ويستنزف مخرجاته — أنبوب غير مقروء قد يُجمّد العملية. */
    private int runNetsh(String... args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>();
        cmd.add("netsh");
        cmd.addAll(Arrays.asList(args));
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process proc = pb.start();
        try (InputStream is = proc.getInputStream()) {
            byte[] buf = new byte[4096];
            while (is.read(buf) >= 0) { /* استنزاف */ }
        }
        return proc.waitFor();
    }

    /** آخر رسالة خطأ من محاولة تشغيل السيرفر (أو null إذا نجح التشغيل). */
    public String getLastStartError() {
        return lastStartError;
    }
    
    public void stopServer() {
        isRunning = false;
        try {
            for (ClientHandler handler : activeClients.values()) {
                handler.close();
            }
            activeClients.clear();
            notifyClientCount();

            // ملاحظة مهمة: لا نغلق قاعدة البيانات هنا.
            // إغلاقها كان يجعل كل الـ DAOs تمسك اتصالاً ميتاً بعد إعادة تشغيل السيرفر.
            // قاعدة البيانات تُغلق فقط عند إنهاء التطبيق عبر shutdown().

            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
            log("[STOP] تم إيقاف السيرفر");

        } catch (IOException e) {
            log("خطأ في إيقاف السيرفر: " + e.getMessage());
        }
    }

    /** يُستدعى مرة واحدة عند إغلاق التطبيق نهائياً: يوقف السيرفر ثم يغلق قاعدة البيانات. */
    public void shutdown() {
        if (isRunning) {
            stopServer();
        }
        // بعد فصل العملاء (لا كتابات جديدة) وقبل إغلاق القاعدة: نسخة بحالة نهاية اليوم
        if (backupManager != null) {
            backupManager.shutdown();
        }
        if (dbManager != null) {
            dbManager.close();
        }
        threadPool.shutdownNow();
        broadcastExecutor.shutdownNow();
    }
    
    private void acceptConnections() {
        while (isRunning && !serverSocket.isClosed()) {
            try {
                Socket clientSocket = serverSocket.accept();
                String clientAddress = clientSocket.getInetAddress().getHostAddress();
                String clientKey = clientAddress + ":" + clientSocket.getPort();
                log("[CONNECT] جهاز متصل: " + clientKey);
                
                ClientHandler handler = new ClientHandler(clientSocket);
                activeClients.put(clientKey, handler);
                notifyClientCount();
                threadPool.submit(handler);
                
            } catch (IOException e) {
                if (!serverSocket.isClosed()) {
                    log("[WARN] خطأ في قبول الاتصال: " + e.getMessage());
                }
            }
        }
    }
    
    public String getLocalIP() {
        try {
            // ترتيب: Prefer Wi-Fi/Ethernet على VMware/VirtualBox
            List<String> fallbacks = new ArrayList<>();
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                String name = ni.getDisplayName().toLowerCase();
                boolean isVirtual = name.contains("vmware") || name.contains("virtualbox")
                    || name.contains("vboxnet") || name.contains("hyper-v")
                    || name.contains("vpn") || name.contains("tunnel")
                    || name.contains("tun") || name.contains("tap");
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();
                    if (addr.isLoopbackAddress() || !(addr instanceof Inet4Address)) continue;
                    String ip = addr.getHostAddress();
                    if (ip.startsWith("169.254.")) continue; // APIPA - not real network
                    if (!isVirtual) return ip; // first real adapter wins
                    fallbacks.add(ip);
                }
            }
            if (!fallbacks.isEmpty()) return fallbacks.get(0);
        } catch (SocketException e) {
            e.printStackTrace();
        }
        return "127.0.0.1";
    }

    public List<String> getAllLocalIPs() {
        List<String> ips = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();
                    if (addr.isLoopbackAddress() || !(addr instanceof Inet4Address)) continue;
                    String ip = addr.getHostAddress();
                    if (!ip.startsWith("169.254.")) {
                        ips.add(ip + " (" + ni.getDisplayName() + ")");
                    }
                }
            }
        } catch (SocketException e) {
            e.printStackTrace();
        }
        return ips;
    }
    
    public boolean isRunning() {
        return isRunning;
    }
    
    // ============ معالج العميل ============
    
    /**
     * صمت العميل الذي يعني موته. العميل ينبض كل ١٥ ثانية، فثلاث دقائق صمت
     * لا تكون إلا انقطاعاً فعلياً — وهي في الوقت نفسه أطول من أي استعلام معقول.
     */
    private static final int CLIENT_IDLE_TIMEOUT_MS = 180_000;

    private class ClientHandler implements Runnable {
        private Socket socket;
        private BufferedReader in;
        private PrintWriter out;
        private String clientAddress;
        private String clientKey;
        
        public ClientHandler(Socket socket) {
            this.socket = socket;
            this.clientAddress = socket.getInetAddress().getHostAddress();
            this.clientKey = clientAddress + ":" + socket.getPort();
            try {
                // بدون هذه الإعدادات يبقى خيط العميل عالقاً في readLine للأبد بعد
                // انقطاع غير نظيف (نوم الجهاز، فصل الشبكة)، فلا يُحذف من activeClients:
                // يتضخّم عدّاد العملاء بأجهزة وهمية، وقد يتجمّد بثّ الإشعارات على الـ EDT
                // وهو يكتب في مقبس ميت حتى يمتلئ الـ buffer.
                socket.setSoTimeout(CLIENT_IDLE_TIMEOUT_MS);
                socket.setKeepAlive(true);
                socket.setTcpNoDelay(true);
                in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
                out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
            } catch (IOException e) {
                log("[ERROR] تعذّر تهيئة اتصال العميل: " + e.getMessage());
            }
        }
        
        @Override
        public void run() {
            try {
                while (true) {
                    String inputLine;
                    try {
                        inputLine = in.readLine();
                    } catch (java.net.SocketTimeoutException te) {
                        // صمت أطول من نبضات العميل ⇒ الاتصال ميت فعلاً.
                        // إنهاء الخيط هنا هو ما يمنع تراكم العملاء الوهميين.
                        log("[DISCONNECT] انقطع العميل (صمت طويل): " + clientAddress);
                        break;
                    }
                    if (inputLine == null) {
                        log("[DISCONNECT] جهاز قطع الاتصال: " + clientAddress);
                        break;
                    }
                    processRequest(inputLine);
                }
            } catch (IOException e) {
                log("[DISCONNECT] جهاز قطع الاتصال: " + clientAddress);
            } finally {
                close();
                activeClients.remove(clientKey);
                notifyClientCount();
            }
        }
        
        private void processRequest(String jsonRequest) {
            MessageProtocol request = null;
            try {
                request = MessageProtocol.fromJson(jsonRequest);
                MessageProtocol response = new MessageProtocol();
                // يعود مع الرد ليصل إلى النافذة التي طلبته وحدها
                response.setRequestId(request.getRequestId());
                String notifyType = null;

                // النبضة تُجاب قبل قفل قاعدة البيانات: لو انتظرت استعلاماً طويلاً
                // لظنّ العميل أن الاتصال مات وقطعه بلا سبب.
                if (MessageProtocol.CMD_PING.equals(request.getCommand())) {
                    response.setCommand(MessageProtocol.CMD_PONG);
                    response.setSuccess(true);
                    sendMessage(response.toJson());
                    return;
                }
                if (request.getCommand() == null) {
                    throw new IllegalArgumentException("طلب بلا أمر");
                }

                synchronized (databaseLock) {
                    switch (request.getCommand()) {
                        
                        // ============ المرضى ============
                        case MessageProtocol.CMD_GET_ALL_PATIENTS:
                            List<Patient> allPatients = patientDAO.getAll();
                            response.setCommand(MessageProtocol.CMD_GET_ALL_PATIENTS);
                            response.setData(gson.toJson(allPatients));
                            response.setSuccess(true);
                            break;

                        case MessageProtocol.CMD_GET_TODAY_PATIENTS:
                            List<Patient> todayPatients = patientDAO.getTodayPatients();
                            response.setCommand(MessageProtocol.CMD_GET_TODAY_PATIENTS);
                            response.setData(gson.toJson(todayPatients));
                            response.setSuccess(true);
                            break;
                            
                        case MessageProtocol.CMD_SEARCH_PATIENTS:
                            List<Patient> searchResults = patientDAO.search(request.getData());
                            response.setCommand(MessageProtocol.CMD_SEARCH_PATIENTS);
                            response.setData(gson.toJson(searchResults));
                            response.setSuccess(true);
                            break;
                            
                        case MessageProtocol.CMD_ADD_PATIENT:
                            Patient newPatient = Patient.fromJson(request.getData());
                            int newId;
                            try {
                                newId = patientDAO.insert(newPatient);
                            } catch (SQLException ex) {
                                throw duplicateNumberOr(ex, newPatient.getPatientNumber());
                            }
                            newPatient.setId(newId);
                            response.setCommand(MessageProtocol.CMD_ADD_PATIENT);
                            response.setData(gson.toJson(newPatient));
                            response.setSuccess(newId > 0);
                            response.setMessage(newId > 0 ? "تمت الإضافة بنجاح" : "فشلت الإضافة");
                            notifyType = "patients";
                            break;
                            
                        case MessageProtocol.CMD_UPDATE_PATIENT:
                            Patient updatePatient = Patient.fromJson(request.getData());
                            // العميل القديم (قبل أيلول) لا يعرف حقل رقم المريض فلا يرسله،
                            // وكان التحديث يكتب NULL فيمسح الرقم بصمت. غياب الحقل ≠ مسحه:
                            // العميل الحالي يرسله دائماً، و"" منه تعني مسحاً مقصوداً.
                            if (!com.google.gson.JsonParser.parseString(request.getData())
                                    .getAsJsonObject().has("patientNumber")) {
                                Patient existing = patientDAO.getById(updatePatient.getId());
                                if (existing != null) {
                                    updatePatient.setPatientNumber(existing.getPatientNumber());
                                }
                            }
                            try {
                                patientDAO.update(updatePatient);
                            } catch (SQLException ex) {
                                throw duplicateNumberOr(ex, updatePatient.getPatientNumber());
                            }
                            response.setCommand(MessageProtocol.CMD_UPDATE_PATIENT);
                            response.setSuccess(true);
                            response.setMessage("تم التحديث بنجاح");
                            notifyType = "patients";
                            break;
                            
                        case MessageProtocol.CMD_DELETE_PATIENT:
                            int patientId = Integer.parseInt(request.getData());
                            patientDAO.delete(patientId);
                            response.setCommand(MessageProtocol.CMD_DELETE_PATIENT);
                            response.setSuccess(true);
                            response.setMessage("تم الحذف بنجاح");
                            notifyType = "patients";
                            break;
                            
                        case MessageProtocol.CMD_GET_PATIENT_BY_ID:
                            int id = Integer.parseInt(request.getData());
                            Patient patient = patientDAO.getById(id);
                            response.setCommand(MessageProtocol.CMD_GET_PATIENT_BY_ID);
                            response.setData(patient != null ? gson.toJson(patient) : "null");
                            response.setSuccess(true);
                            break;

                        case MessageProtocol.CMD_FIND_DUPLICATE:
                            try {
                                com.google.gson.JsonObject dupReq = com.google.gson.JsonParser.parseString(request.getData()).getAsJsonObject();
                                String dupName = dupReq.has("name") ? dupReq.get("name").getAsString() : "";
                                String dupFather = dupReq.has("father") ? dupReq.get("father").getAsString() : "";
                                String dupMother = dupReq.has("mother") ? dupReq.get("mother").getAsString() : "";
                                Patient dupPatient = patientDAO.findDuplicate(dupName, dupFather, dupMother);
                                response.setCommand(MessageProtocol.CMD_FIND_DUPLICATE);
                                response.setData(dupPatient != null ? gson.toJson(dupPatient) : "null");
                                response.setSuccess(true);
                            } catch (Exception ex) {
                                response.setCommand(MessageProtocol.CMD_FIND_DUPLICATE);
                                response.setData("null");
                                response.setSuccess(true);
                            }
                            break;

                        case MessageProtocol.CMD_FIND_BY_NUMBER: {
                            com.google.gson.JsonObject numReq =
                                com.google.gson.JsonParser.parseString(request.getData()).getAsJsonObject();
                            String wantedNumber = numReq.has("number") ? numReq.get("number").getAsString() : "";
                            int excludeId = numReq.has("excludeId") ? numReq.get("excludeId").getAsInt() : 0;
                            Patient numberOwner = patientDAO.findByPatientNumber(wantedNumber, excludeId);
                            response.setCommand(MessageProtocol.CMD_FIND_BY_NUMBER);
                            response.setData(numberOwner != null ? gson.toJson(numberOwner) : "null");
                            response.setSuccess(true);
                            break;
                        }
                            
                        // ============ الزيارات ============
                        case MessageProtocol.CMD_ADD_VISIT:
                            Visit newVisit = Visit.fromJson(request.getData());
                            int visitId = visitDAO.insert(newVisit);
                            newVisit.setId(visitId);
                            response.setCommand(MessageProtocol.CMD_ADD_VISIT);
                            response.setData(gson.toJson(newVisit));
                            response.setSuccess(visitId > 0);
                            response.setMessage(visitId > 0 ? "تمت إضافة الزيارة" : "فشلت الإضافة");
                            notifyType = "visits";
                            break;
                            
                        case MessageProtocol.CMD_DELETE_VISIT:
                            int delVisitId = Integer.parseInt(request.getData());
                            visitDAO.delete(delVisitId);
                            response.setCommand(MessageProtocol.CMD_DELETE_VISIT);
                            response.setSuccess(true);
                            response.setMessage("تم حذف الزيارة");
                            notifyType = "visits";
                            break;
                            
                        case MessageProtocol.CMD_GET_VISITS_BY_PATIENT:
                            int pId = Integer.parseInt(request.getData());
                            List<Visit> patientVisits = visitDAO.getByPatientId(pId);
                            response.setCommand(MessageProtocol.CMD_GET_VISITS_BY_PATIENT);
                            response.setData(gson.toJson(patientVisits));
                            response.setSuccess(true);
                            break;

                        case MessageProtocol.CMD_GET_VISIT_SUMMAS:
                            List<VisitDAO.VisitSummary> summaries = visitDAO.getAllSummaries();
                            response.setCommand(MessageProtocol.CMD_GET_VISIT_SUMMAS);
                            response.setData(gson.toJson(summaries));
                            response.setSuccess(true);
                            break;
                            
                        // ============ صور الأشعة ============
                        case MessageProtocol.CMD_GET_DAY_XRAYS: {
                            int dayVisitId = Integer.parseInt(request.getData());
                            List<XrayImage> dayImages = xrayImageDAO.getByPatientDayOfVisit(dayVisitId);
                            response.setCommand(MessageProtocol.CMD_GET_DAY_XRAYS);
                            response.setData(gson.toJson(dayImages));
                            response.setSuccess(true);
                            break;
                        }

                        case MessageProtocol.CMD_ADD_XRAY: {
                            XrayImage newXray = XrayImage.fromJson(request.getData());
                            // نوع صورة مختلف ⇒ فحص مستقل ⇒ زيارة مستقلة بتقريرها الخاص
                            addXrayInResolvedVisit(newXray);
                            response.setCommand(MessageProtocol.CMD_ADD_XRAY);
                            response.setData(gson.toJson(newXray));
                            response.setSuccess(true);
                            response.setMessage("تمت إضافة الصورة");
                            // "xrays" يعيد تحميل قوائم الزيارات أيضاً في كل اللوحات،
                            // فيغطي حالة إنشاء زيارة جديدة دون فقدان تنظيف كاش الصور
                            notifyType = "xrays";
                            break;
                        }

                        case MessageProtocol.CMD_UPDATE_XRAY: {
                            XrayImage updateXray = XrayImage.fromJson(request.getData());
                            // تغيير النوع قد يستلزم نقل الصورة إلى زيارة أخرى
                            updateXrayInResolvedVisit(updateXray);
                            response.setCommand(MessageProtocol.CMD_UPDATE_XRAY);
                            response.setSuccess(true);
                            response.setMessage("تم تحديث الصورة");
                            notifyType = "xrays";
                            break;
                        }
                            
                        case MessageProtocol.CMD_DELETE_XRAY:
                            int delXrayId = Integer.parseInt(request.getData());
                            xrayImageDAO.delete(delXrayId);
                            response.setCommand(MessageProtocol.CMD_DELETE_XRAY);
                            response.setSuccess(true);
                            response.setMessage("تم حذف الصورة");
                            notifyType = "xrays";
                            break;
                            
                        case MessageProtocol.CMD_GET_XRAYS_BY_VISIT:
                            int vId = Integer.parseInt(request.getData());
                            List<XrayImage> visitXrays = xrayImageDAO.getByVisitId(vId);
                            response.setCommand(MessageProtocol.CMD_GET_XRAYS_BY_VISIT);
                            response.setData(gson.toJson(visitXrays));
                            response.setSuccess(true);
                            break;
                            
                        // ============ أنواع الصور ============
                        case MessageProtocol.CMD_GET_IMAGE_TYPES:
                            List<String> imageTypes = imageTypeDAO.getAll();
                            response.setCommand(MessageProtocol.CMD_GET_IMAGE_TYPES);
                            response.setData(gson.toJson(imageTypes));
                            response.setSuccess(true);
                            break;
                            
                        case MessageProtocol.CMD_ADD_IMAGE_TYPE:
                            boolean imageTypeAdded = imageTypeDAO.insert(request.getData());
                            response.setCommand(MessageProtocol.CMD_ADD_IMAGE_TYPE);
                            response.setSuccess(imageTypeAdded);
                            response.setData(imageTypeAdded ? request.getData() : "");
                            response.setMessage(imageTypeAdded ? "تمت إضافة النوع" : "النوع موجود مسبقاً");
                            notifyType = "lookups";
                            break;
                            
                        // ============ الأطباء/المراكز ============
                        case MessageProtocol.CMD_GET_DOCTOR_CENTERS:
                            List<String> doctorCenters = doctorCenterDAO.getAll();
                            response.setCommand(MessageProtocol.CMD_GET_DOCTOR_CENTERS);
                            response.setData(gson.toJson(doctorCenters));
                            response.setSuccess(true);
                            break;
                            
                        case MessageProtocol.CMD_ADD_DOCTOR_CENTER:
                            boolean doctorCenterAdded = doctorCenterDAO.insert(request.getData());
                            response.setCommand(MessageProtocol.CMD_ADD_DOCTOR_CENTER);
                            response.setSuccess(doctorCenterAdded);
                            response.setData(doctorCenterAdded ? request.getData() : "");
                            response.setMessage(doctorCenterAdded ? "تمت الإضافة" : "الاسم موجود مسبقاً");
                            notifyType = "lookups";
                            break;
                            
                        // ============ التقارير ============
                        case MessageProtocol.CMD_SAVE_REPORT:
                            com.google.gson.JsonObject reportData = gson.fromJson(request.getData(), com.google.gson.JsonObject.class);
                            int reportVisitId = reportData.get("visitId").getAsInt();
                            String reportType = reportData.get("reportType").getAsString();
                            String reportContent = reportData.get("reportContent").getAsString();
                            visitDAO.saveReport(reportVisitId, reportType, reportContent);
                            response.setCommand(MessageProtocol.CMD_SAVE_REPORT);
                            response.setSuccess(true);
                            response.setMessage("تم حفظ التقرير");
                            notifyType = "visits";
                            break;
                            
                        case MessageProtocol.CMD_GET_REPORT:
                            int reportVisitId2 = Integer.parseInt(request.getData());
                            Visit reportVisit = visitDAO.getById(reportVisitId2);
                            response.setCommand(MessageProtocol.CMD_GET_REPORT);
                            if (reportVisit != null) {
                                com.google.gson.JsonObject reportResult = new com.google.gson.JsonObject();
                                // ليتحقق العميل أن التقرير لزيارته — لا لزيارة طلبتها لوحة أخرى
                                reportResult.addProperty("visitId", reportVisit.getId());
                                reportResult.addProperty("reportType", reportVisit.getReportType() != null ? reportVisit.getReportType() : "");
                                reportResult.addProperty("reportContent", reportVisit.getReportContent() != null ? reportVisit.getReportContent() : "");
                                if (reportVisit.getCreatedAt() != null) {
                                    reportResult.addProperty("createdAt",
                                        new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", java.util.Locale.ROOT).format(reportVisit.getCreatedAt()));
                                }
                                response.setData(reportResult.toString());
                            } else {
                                response.setData("null");
                            }
                            response.setSuccess(true);
                            break;
                            
                        // ============ تقارير الأطباء ============
                        case MessageProtocol.CMD_GET_DOCTOR_NAMES:
                            response.setCommand(MessageProtocol.CMD_GET_DOCTOR_NAMES);
                            synchronized (databaseLock) {
                                response.setData(gson.toJson(visitDAO.getDistinctDoctorNames()));
                            }
                            response.setSuccess(true);
                            break;

                        case MessageProtocol.CMD_GET_DOCTOR_REPORTS:
                            response.setCommand(MessageProtocol.CMD_GET_DOCTOR_REPORTS);
                            com.google.gson.JsonObject doctorReq = gson.fromJson(request.getData(), com.google.gson.JsonObject.class);
                            String doctorNameQ = doctorReq.get("doctor").getAsString();
                            String doctorFrom = doctorReq.get("from").getAsString();
                            String doctorTo = doctorReq.get("to").getAsString();
                            synchronized (databaseLock) {
                                response.setData(gson.toJson(
                                    visitDAO.getReportsByDoctorAndRange(doctorNameQ, doctorFrom, doctorTo)));
                            }
                            response.setSuccess(true);
                            break;

                        case MessageProtocol.CMD_GET_VISIT_BY_ID:
                            int visitById = Integer.parseInt(request.getData());
                            Visit singleVisit = visitDAO.getById(visitById);
                            response.setCommand(MessageProtocol.CMD_GET_VISIT_BY_ID);
                            response.setData(singleVisit != null ? gson.toJson(singleVisit) : "null");
                            response.setSuccess(true);
                            break;
                            
                        // ============ القوائم المرجعية ============
                        case MessageProtocol.CMD_LOOKUP_GET: {
                            String lookupCategory = request.getData();
                            List<String> lookupItems = getLookupDAO(lookupCategory).getAll();
                            com.google.gson.JsonObject lookupResult = new com.google.gson.JsonObject();
                            lookupResult.addProperty("category", lookupCategory);
                            lookupResult.add("items", gson.toJsonTree(lookupItems));
                            response.setCommand(MessageProtocol.CMD_LOOKUP_GET);
                            response.setData(lookupResult.toString());
                            response.setSuccess(true);
                            break;
                        }
                        case MessageProtocol.CMD_LOOKUP_ADD: {
                            String[] a = gson.fromJson(request.getData(), String[].class);
                            boolean ok = getLookupDAO(a[0]).insert(a[1]);
                            response.setCommand(MessageProtocol.CMD_LOOKUP_ADD);
                            response.setSuccess(ok);
                            response.setMessage(ok ? "\u062A\u0645\u062A \u0627\u0644\u0625\u0636\u0627\u0641\u0629" : "\u0645\u0648\u062C\u0648\u062F \u0645\u0633\u0628\u0642\u0627\u064B");
                            notifyType = "lookups";
                            break;
                        }
                        case MessageProtocol.CMD_LOOKUP_DELETE: {
                            String[] a = gson.fromJson(request.getData(), String[].class);
                            response.setCommand(MessageProtocol.CMD_LOOKUP_DELETE);
                            response.setSuccess(getLookupDAO(a[0]).delete(a[1]));
                            notifyType = "lookups";
                            break;
                        }
                        case MessageProtocol.CMD_LOOKUP_RENAME: {
                            String[] a = gson.fromJson(request.getData(), String[].class);
                            boolean ok = getLookupDAO(a[0]).rename(a[1], a[2]);
                            response.setCommand(MessageProtocol.CMD_LOOKUP_RENAME);
                            response.setSuccess(ok);
                            response.setMessage(ok ? "\u062A\u0645" : "\u0627\u0644\u0627\u0633\u0645 \u0645\u0633\u062A\u062E\u062F\u0645 \u0623\u0648 \u063A\u064A\u0631 \u0645\u0648\u062C\u0648\u062F");
                            notifyType = "lookups";
                            break;
                        }

                        // ============ قوالب التقارير ============
                        case MessageProtocol.CMD_GET_ALL_TEMPLATES: {
                            java.util.List<String[]> templates = getReportTemplateDAO().getAll();
                            response.setCommand(MessageProtocol.CMD_GET_ALL_TEMPLATES);
                            response.setData(gson.toJson(templates));
                            response.setSuccess(true);
                            break;
                        }
                        case MessageProtocol.CMD_ADD_TEMPLATE: {
                            String[] tpl = gson.fromJson(request.getData(), String[].class);
                            boolean ok = getReportTemplateDAO().insert(tpl[0], tpl[1], tpl[2]);
                            response.setCommand(MessageProtocol.CMD_ADD_TEMPLATE);
                            response.setSuccess(ok);
                            response.setMessage(ok ? "\u062A\u0645\u062A \u0625\u0636\u0627\u0641\u0629 \u0627\u0644\u0642\u0627\u0644\u0628" : "\u0641\u0634\u0644\u062A \u0627\u0644\u0625\u0636\u0627\u0641\u0629");
                            break;
                        }
                        case MessageProtocol.CMD_UPDATE_TEMPLATE: {
                            String[] tpl = gson.fromJson(request.getData(), String[].class);
                            int tplId = Integer.parseInt(tpl[0]);
                            boolean ok = getReportTemplateDAO().update(tplId, tpl[1], tpl[2], tpl[3]);
                            response.setCommand(MessageProtocol.CMD_UPDATE_TEMPLATE);
                            response.setSuccess(ok);
                            response.setMessage(ok ? "\u062A\u0645 \u0627\u0644\u062A\u062D\u062F\u064A\u062B" : "\u0641\u0634\u0644 \u0627\u0644\u062A\u062D\u062F\u064A\u062B");
                            break;
                        }
                        case MessageProtocol.CMD_DELETE_TEMPLATE: {
                            int tplId = Integer.parseInt(request.getData());
                            boolean ok = getReportTemplateDAO().delete(tplId);
                            response.setCommand(MessageProtocol.CMD_DELETE_TEMPLATE);
                            response.setSuccess(ok);
                            response.setMessage(ok ? "\u062A\u0645 \u062D\u0630\u0641 \u0627\u0644\u0642\u0627\u0644\u0628" : "\u0641\u0634\u0644 \u0627\u0644\u062D\u0630\u0641");
                            break;
                        }
                        
                        default:
                            response.setCommand(MessageProtocol.CMD_ERROR);
                            response.setSuccess(false);
                            response.setMessage("أمر غير معروف: " + request.getCommand());
                    }
                }
                
                sendMessage(response.toJson());
                
                if (notifyType != null) {
                    // على خيط البثّ: عميل متوقف كان يعطّل خيط العميل الذي أرسل الطلب
                    final String type = notifyType;
                    broadcastExecutor.submit(() -> broadcastToAllClients(type, clientKey));
                    fireLocalDataChanged(notifyType);
                }
                
            } catch (Exception e) {
                log("[ERROR] خطأ: " + e.getMessage());
                e.printStackTrace();
                
                MessageProtocol errorResponse = new MessageProtocol();
                errorResponse.setCommand(MessageProtocol.CMD_ERROR);
                errorResponse.setSuccess(false);
                errorResponse.setMessage("خطأ: " + e.getMessage());
                // بلا هذين لا يعرف العميل أي طلب فشل، فتعرض كل نوافذه الخطأ
                if (request != null) {
                    errorResponse.setRequestId(request.getRequestId());
                    errorResponse.setRequestCommand(request.getCommand());
                }
                sendMessage(errorResponse.toJson());
            }
        }
        
        public void sendMessage(String message) {
            if (out == null) return;
            out.println(message);
            out.flush();
            // PrintWriter يبتلع أخطاء الكتابة. بدون هذا الفحص يضيع الرد بصمت على
            // الطرفين: العميل ينتظر ردّاً لن يصل، والسيرفر لا يعلم أنه لم يصل.
            if (out.checkError()) {
                log("[WARN] فشل إرسال رد إلى: " + clientAddress);
            }
        }
        
        public void close() {
            try {
                if (out != null) out.close();
                if (in != null) in.close();
                if (socket != null) socket.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }
}