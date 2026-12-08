package com.client.xray.clinic.network;

import com.client.xray.clinic.models.Patient;
import com.client.xray.clinic.models.Visit;
import com.client.xray.clinic.models.XrayImage;
import com.client.xray.clinic.models.DoctorReportRecord;
import com.client.xray.clinic.utils.Logger;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class ClientManager {
    private static ClientManager instance;
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private volatile boolean isConnected = false;
    private Gson gson;
    private Logger logger;
    private Thread receiverThread;
    private Thread reconnectThread;

    private String lastServerIP = "";
    private int lastServerPort = 0;
    private boolean autoReconnect = true;
    private int reconnectInterval = 5;
    // إعادة محاولة غير محدودة: في العيادة قد يُعاد تشغيل السيرفر أو تنقطع الشبكة لدقائق
    private static final int MAX_RECONNECT_DELAY = 30;
    private volatile boolean isReconnecting = false;

    // ===== كشف الاتصال نصف-المفتوح =====
    // بلا هذا يظل readLine محجوزاً للأبد بعد انقطاع غير نظيف (نوم الجهاز، مهلة خمول
    // في الراوتر، فصل كهرباء السيرفر)، فتبقى الواجهة تعرض «متصل» بينما كل طلب بحث
    // يُكتب في socket ميت ولا يعود رد أبداً.
    private static final int SOCKET_READ_TIMEOUT_MS = 30_000;
    private static final int HEARTBEAT_INTERVAL_MS  = 15_000;
    /**
     * لا نسمع شيئاً لهذه المدة ⇒ الاتصال ميت.
     *
     * يجب أن تتجاوز أطول استعلام ممكن بفارق مريح: السيرفر يعالج طلبات كل عميل
     * بالتسلسل على خيط واحد، فنبضة العميل تنتظر انتهاء طلبه البطيء ولا تُجاب.
     * عتبة قصيرة كانت تقطع الاتصال أثناء استعلام سليم فيضيع الرد — وإن كان
     * الطلب كتابةً (إضافة مريض أو صورة) أعادت الموظفة الإدخال فتكرّر السجلّ.
     */
    private static final int STALE_AFTER_MS = 180_000;

    private volatile Thread heartbeatThread;
    private volatile long lastReceivedAt;

    private Consumer<Boolean> connectionCallback;
    // CopyOnWriteArrayList: خيط الاستقبال يقرأ بينما الـ EDT يضيف/يحذف عند فتح وإغلاق النوافذ
    private final List<BiConsumer<String, String>> responseHandlers = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final List<Consumer<String>> disconnectionListeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    // ===== ردود موجّهة لطالبها =====
    // responseHandlers تبثّ كل رد لكل النوافذ المفتوحة. هذا يكفي للإشعارات، لكنه
    // جعل نافذة تقرير تأخذ ردّ GET_REPORT طلبته لوحة أخرى لزيارة أخرى، وجعل أي
    // ERROR يُفسَّر فشلاً لكل عملية معلّقة في كل نافذة. request() يربط الرد بطلبه.
    /** أطول انتظار لرد موجّه قبل إبلاغ الطالب بالفشل. */
    public static final int REPLY_TIMEOUT_MS = 20_000;
    private final java.util.concurrent.atomic.AtomicLong requestSeq = new java.util.concurrent.atomic.AtomicLong();
    private final Map<String, Consumer<MessageProtocol>> pendingReplies = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.ScheduledExecutorService replyTimer =
        java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "xrayclinic-reply-timeout");
            t.setDaemon(true);
            return t;
        });

    private ClientManager() {
        gson = new GsonBuilder().setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS").create();
        logger = Logger.getInstance();
    }

    public static synchronized ClientManager getInstance() {
        if (instance == null) {
            instance = new ClientManager();
        }
        return instance;
    }

    public void setConnectionCallback(Consumer<Boolean> callback) { this.connectionCallback = callback; }
    public void addResponseHandler(BiConsumer<String, String> handler) { if (!responseHandlers.contains(handler)) responseHandlers.add(handler); }
    public void removeResponseHandler(BiConsumer<String, String> handler) { responseHandlers.remove(handler); }

    public void addDisconnectionListener(Consumer<String> listener) { disconnectionListeners.add(listener); }

    private void notifyDisconnection(String message) {
        for (Consumer<String> l : disconnectionListeners) {
            try { l.accept(message); } catch (Exception e) { logger.error("خطأ في إشعار listener", e); }
        }
    }

    // ============ الاتصال ============

    public boolean connect(String serverIP, int port) {
        lastServerIP = serverIP;
        lastServerPort = port;

        try {
            socket = new Socket();
            socket.connect(new java.net.InetSocketAddress(serverIP, port), 5000);
            configureSocket(socket);
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
            isConnected = true;
            isReconnecting = false;
            autoReconnect = true;
            lastReceivedAt = System.currentTimeMillis();

            startReceiving();
            startHeartbeat();

            logger.info("متصل بالسيرفر: " + serverIP + ":" + port);

            if (connectionCallback != null) {
                connectionCallback.accept(true);
            }

            return true;

        } catch (IOException e) {
            logger.error("فشل الاتصال بالسيرفر", e);

            if (connectionCallback != null) {
                connectionCallback.accept(false);
            }

            if (autoReconnect) {
                startReconnect();
            }

            return false;
        }
    }

    public void disconnect() {
        autoReconnect = false;
        isReconnecting = false;
        stopReconnect();
        closeConnection();

        logger.info("تم قطع الاتصال بالسيرفر");

        if (connectionCallback != null) {
            connectionCallback.accept(false);
        }
    }

    private void closeConnection() {
        isConnected = false;
        // الردود المنتظرة لن تصل على هذا الاتصال: نُبلغ أصحابها بدل تركهم معلّقين
        failAllPending("انقطع الاتصال بالسيرفر قبل وصول الرد. تحقق من البيانات قبل إعادة المحاولة.");
        if (heartbeatThread != null) {
            heartbeatThread.interrupt();
            heartbeatThread = null;
        }
        try {
            if (out != null) out.close();
            if (in != null) in.close();
            if (socket != null) socket.close();
        } catch (IOException e) {
            logger.error("خطأ في إغلاق الاتصال", e);
        }
    }

    // ============ إعادة الاتصال التلقائي ============

    private synchronized void startReconnect() {
        // فحص-ثم-ضبط ذرّي: كان خيطان يمرّان معاً فيتسابق خيطا إعادة اتصال
        // على الحقول socket/out/in ويُسرَّب أحد الاتصالين.
        if (isReconnecting) return;
        isReconnecting = true;

        reconnectThread = new Thread(() -> {
            int attempts = 0;

            while (isReconnecting && !isConnected) {
                attempts++;
                logger.info("محاولة إعادة الاتصال " + attempts + " ...");
                notifyDisconnection("محاولة إعادة الاتصال " + attempts + "...");

                try {
                    socket = new Socket();
                    socket.connect(new java.net.InetSocketAddress(lastServerIP, lastServerPort), 5000);
                    configureSocket(socket);
                    out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
                    in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
                    isConnected = true;
                    lastReceivedAt = System.currentTimeMillis();

                    startReceiving();
                    startHeartbeat();

                    logger.info("تمت إعادة الاتصال بنجاح بعد " + attempts + " محاولات");
                    if (connectionCallback != null) { connectionCallback.accept(true); }
                    notifyDisconnection("تمت إعادة الاتصال");
                    break;

                } catch (IOException e) {
                    logger.warning("فشلت المحاولة " + attempts);
                    // فاصل تصاعدي: 5 ← 10 ← 20 ← 30 ثانية (سقف) — لا نُغرق الشبكة بمحاولات
                    int delay = Math.min(reconnectInterval * (1 << Math.min(attempts - 1, 3)), MAX_RECONNECT_DELAY);
                    for (int i = delay; i > 0 && isReconnecting; i--) {
                        notifyDisconnection("إعادة المحاولة خلال " + i + " ثانية...");
                        try { Thread.sleep(1000); } catch (InterruptedException ie) { break; }
                    }
                }
            }

            isReconnecting = false;
            // نصل هنا فقط إذا نجح الاتصال أو أوقف المستخدم المحاولات يدوياً
            if (!isConnected) {
                closeConnection();
                notifyDisconnection("توقفت محاولات إعادة الاتصال.");
                if (connectionCallback != null) { connectionCallback.accept(false); }
            }
        });

        reconnectThread.setDaemon(true);
        reconnectThread.start();
    }

    private void stopReconnect() {
        isReconnecting = false;
        if (reconnectThread != null) {
            reconnectThread.interrupt();
            reconnectThread = null;
        }
    }

    // ============ استقبال الرسائل ============

    /** إعدادات لازمة لكشف انقطاع الاتصال بدل الانتظار إلى ما لا نهاية. */
    private void configureSocket(Socket s) {
        try {
            s.setSoTimeout(SOCKET_READ_TIMEOUT_MS);
            s.setKeepAlive(true);
            s.setTcpNoDelay(true);
        } catch (SocketException e) {
            logger.warning("تعذّر ضبط خصائص الاتصال: " + e.getMessage());
        }
    }

    private void startReceiving() {
        receiverThread = new Thread(() -> {
            try {
                while (isConnected) {
                    String responseLine;
                    try {
                        responseLine = in.readLine();
                    } catch (SocketTimeoutException te) {
                        // الصمت وحده ليس انقطاعاً: نتحقق من آخر وصول فعلي.
                        // النبضة تصل كل 15 ثانية، فتجاوز 45 ثانية يعني أن الاتصال مات.
                        if (System.currentTimeMillis() - lastReceivedAt > STALE_AFTER_MS) {
                            logger.warning("لم يردّ السيرفر على النبضات — الاتصال معطّل");
                            if (isConnected) handleConnectionLost();
                            return;
                        }
                        continue;
                    }
                    if (responseLine == null) {
                        if (isConnected) {
                            logger.warning("أغلق السيرفر الاتصال");
                            handleConnectionLost();
                        }
                        return;
                    }

                    lastReceivedAt = System.currentTimeMillis();
                    logger.debug("استلام: " + responseLine);
                    try {
                        MessageProtocol response = MessageProtocol.fromJson(responseLine);
                        String cmd = response.getCommand() != null ? response.getCommand() : MessageProtocol.CMD_ERROR;
                        if (MessageProtocol.CMD_PONG.equals(cmd)) continue;   // نبضة، لا تعني أحداً
                        // رد على request(): لطالبه وحده، ولا يُبثّ لبقية النوافذ.
                        // لا طالب (انتهت مهلته) ⇒ يُهمل، فقد أُبلغ صاحبه بالفشل سلفاً.
                        if (response.getRequestId() != null) {
                            Consumer<MessageProtocol> cb = pendingReplies.remove(response.getRequestId());
                            if (cb != null) deliver(cb, response);
                            else logger.warning("رد متأخر أُهمل: " + cmd);
                            continue;
                        }
                        String data = response.isSuccess() ? response.getData() : response.getMessage();
                        for (BiConsumer<String, String> h : responseHandlers) {
                            try { h.accept(cmd, data); } catch (Exception e) { logger.error("خطأ في handler", e); }
                        }
                    } catch (Exception e) {
                        logger.error("خطأ في معالجة الرد", e);
                    }
                }
            } catch (IOException e) {
                if (isConnected) {
                    logger.warning("انقطع الاتصال بالسيرفر");
                    handleConnectionLost();
                }
            }
        });
        receiverThread.setDaemon(true);
        receiverThread.start();
    }

    /** يرسل نبضة دورية ليتحقق أن الطرف الآخر ما زال يستجيب فعلاً. */
    private void startHeartbeat() {
        Thread previous = heartbeatThread;
        if (previous != null) previous.interrupt();
        heartbeatThread = new Thread(() -> {
            while (isConnected) {
                try {
                    Thread.sleep(HEARTBEAT_INTERVAL_MS);
                } catch (InterruptedException e) {
                    return;
                }
                if (!isConnected) return;
                sendRequest(new MessageProtocol(MessageProtocol.CMD_PING, ""));
            }
        }, "xrayclinic-heartbeat");
        heartbeatThread.setDaemon(true);
        heartbeatThread.start();
    }

    /**
     * قابل للاستدعاء من خيط الاستقبال وخيط النبض والـ EDT معاً (عبر فشل الإرسال).
     * بدون التزامن كان اثنان يمرّان معاً فيُنشأ خيطا إعادة اتصال ويُسرَّب مقبس حيّ
     * يبقى في قائمة عملاء السيرفر ويضخّم عدّادهم.
     */
    private synchronized void handleConnectionLost() {
        if (!isConnected && isReconnecting) return;   // انقطاع معالَج سلفاً
        closeConnection();
        if (autoReconnect) {
            startReconnect();
        } else {
            notifyDisconnection("انقطع الاتصال بالسيرفر");
            if (connectionCallback != null) { connectionCallback.accept(false); }
        }
    }

    // ============ أوامر المرضى ============

    public void requestAllPatients() {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_ALL_PATIENTS, ""));
    }

    public void requestTodayPatients() {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_TODAY_PATIENTS, ""));
    }

    public void searchPatients(String keyword) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_SEARCH_PATIENTS, keyword));
    }

    public void addPatient(Patient patient) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_ADD_PATIENT, patient.toJson()));
    }

    public void updatePatient(Patient patient) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_UPDATE_PATIENT, patient.toJson()));
    }

    public void deletePatient(int patientId) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_DELETE_PATIENT, String.valueOf(patientId)));
    }

    public void getPatientById(int patientId) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_PATIENT_BY_ID, String.valueOf(patientId)));
    }

    public void findDuplicate(String name, String father, String mother) {
        com.google.gson.JsonObject obj = new com.google.gson.JsonObject();
        obj.addProperty("name", name);
        obj.addProperty("father", father);
        obj.addProperty("mother", mother);
        sendRequest(new MessageProtocol(MessageProtocol.CMD_FIND_DUPLICATE, obj.toString()));
    }

    /**
     * يسأل السيرفر عمّن يحمل رقم المريض المكتوب.
     *
     * الفحص على السيرفر لا في القائمة المحمّلة محلياً: تلك قد تقتصر على
     * مرضى اليوم، فرقم يحمله مريض قديم لن يُكتشف.
     *
     * @param excludeId معرّف المريض الجاري تعديله، أو 0 عند إضافة مريض جديد
     */
    public void findByPatientNumber(String number, int excludeId) {
        com.google.gson.JsonObject obj = new com.google.gson.JsonObject();
        obj.addProperty("number", number);
        obj.addProperty("excludeId", excludeId);
        sendRequest(new MessageProtocol(MessageProtocol.CMD_FIND_BY_NUMBER, obj.toString()));
    }

    // ============ أوامر الزيارات ============

    /** كل صور المريض في يوم هذه الزيارة — للإيصال المجمّع. */
    public void getDayXrays(int visitId) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_DAY_XRAYS, String.valueOf(visitId)));
    }

    public void addVisit(Visit visit) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_ADD_VISIT, visit.toJson()));
    }

    public void deleteVisit(int visitId) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_DELETE_VISIT, String.valueOf(visitId)));
    }

    public void getVisitsByPatient(int patientId) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_VISITS_BY_PATIENT, String.valueOf(patientId)));
    }

    public void getVisitSummaries() {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_VISIT_SUMMAS, ""));
    }

    public void getVisitById(int visitId) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_VISIT_BY_ID, String.valueOf(visitId)));
    }

    // ============ أوامر صور الأشعة ============

    public void addXrayImage(XrayImage image) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_ADD_XRAY, image.toJson()));
    }

    public void updateXrayImage(XrayImage image) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_UPDATE_XRAY, image.toJson()));
    }

    public void deleteXrayImage(int xrayId) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_DELETE_XRAY, String.valueOf(xrayId)));
    }

    public void getXraysByVisit(int visitId) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_XRAYS_BY_VISIT, String.valueOf(visitId)));
    }

    // ============ أوامر التقارير ============

    public void saveReport(int visitId, String reportType, String reportContent) {
        JsonObject obj = new JsonObject();
        obj.addProperty("visitId", visitId);
        obj.addProperty("reportType", reportType);
        obj.addProperty("reportContent", reportContent);
        sendRequest(new MessageProtocol(MessageProtocol.CMD_SAVE_REPORT, obj.toString()));
    }

    public void getReport(int visitId) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_REPORT, String.valueOf(visitId)));
    }

    // ============ تقارير الأطباء ============

    public void getDoctorNames() {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_DOCTOR_NAMES, ""));
    }

    public void getDoctorReports(String doctor, String fromDate, String toDate) {
        JsonObject obj = new JsonObject();
        obj.addProperty("doctor", doctor);
        obj.addProperty("from", fromDate);
        obj.addProperty("to", toDate);
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_DOCTOR_REPORTS, obj.toString()));
    }

    // ============ أوامر أنواع الصور ============

    public void getImageTypes() {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_IMAGE_TYPES, ""));
    }

    public void addImageType(String name) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_ADD_IMAGE_TYPE, name));
    }

    // ============ أوامر الأطباء/المراكز ============

    public void getDoctorCenters() {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_DOCTOR_CENTERS, ""));
    }

    public void addDoctorCenter(String name) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_ADD_DOCTOR_CENTER, name));
    }

    // ============ أوامر القوائم المرجعية ============

    public void lookupGet(String category) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_LOOKUP_GET, category));
    }

    public void lookupAdd(String category, String name) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_LOOKUP_ADD, gson.toJson(new String[]{category, name})));
    }

    public void lookupDelete(String category, String name) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_LOOKUP_DELETE, gson.toJson(new String[]{category, name})));
    }

    public void lookupRename(String category, String oldName, String newName) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_LOOKUP_RENAME, gson.toJson(new String[]{category, oldName, newName})));
    }

    // ============ أوامر قالب التقارير ============

    public void requestAllTemplates() {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_GET_ALL_TEMPLATES, ""));
    }

    public void addTemplate(String name, String category, String content) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_ADD_TEMPLATE, gson.toJson(new String[]{name, category, content})));
    }

    public void updateTemplate(int id, String name, String category, String content) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_UPDATE_TEMPLATE, gson.toJson(new String[]{String.valueOf(id), name, category, content})));
    }

    public void deleteTemplate(int id) {
        sendRequest(new MessageProtocol(MessageProtocol.CMD_DELETE_TEMPLATE, String.valueOf(id)));
    }

    // ============ الإرسال ============

    /**
     * يرسل طلباً ويسلّم ردّه إلى {@code onReply} وحده — لا يُبثّ لبقية النوافذ.
     *
     * يُستدعى onReply مرة واحدة بالضبط: بالرد، أو برد فشل (success=false،
     * command=ERROR) عند انقطاع الاتصال أو بعد {@link #REPLY_TIMEOUT_MS}.
     * يُستدعى من خيط الشبكة: على المستدعي الانتقال إلى الـ EDT بنفسه.
     */
    public void request(MessageProtocol req, Consumer<MessageProtocol> onReply) {
        String id = "r" + requestSeq.incrementAndGet();
        req.setRequestId(id);
        pendingReplies.put(id, onReply);
        replyTimer.schedule(() -> failPending(id, "لم يصل رد من السيرفر. تحقق من البيانات قبل إعادة المحاولة."),
            REPLY_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
        if (!isConnected) {
            failPending(id, "غير متصل بالسيرفر");
            return;
        }
        sendRequest(req);
    }

    private void failPending(String id, String message) {
        Consumer<MessageProtocol> cb = pendingReplies.remove(id);
        if (cb == null) return;   // وصل الرد أو فشل سلفاً
        MessageProtocol r = new MessageProtocol(MessageProtocol.CMD_ERROR, null);
        r.setSuccess(false);
        r.setMessage(message);
        r.setRequestId(id);
        deliver(cb, r);
    }

    private void failAllPending(String message) {
        for (String id : new ArrayList<>(pendingReplies.keySet())) {
            failPending(id, message);
        }
    }

    private void deliver(Consumer<MessageProtocol> cb, MessageProtocol reply) {
        try {
            cb.accept(reply);
        } catch (Exception e) {
            logger.error("خطأ في معالجة رد موجّه", e);
        }
    }

    public void getReport(int visitId, Consumer<MessageProtocol> onReply) {
        request(new MessageProtocol(MessageProtocol.CMD_GET_REPORT, String.valueOf(visitId)), onReply);
    }

    public void getXraysByVisit(int visitId, Consumer<MessageProtocol> onReply) {
        request(new MessageProtocol(MessageProtocol.CMD_GET_XRAYS_BY_VISIT, String.valueOf(visitId)), onReply);
    }

    public void saveReport(int visitId, String reportType, String reportContent, Consumer<MessageProtocol> onReply) {
        JsonObject obj = new JsonObject();
        obj.addProperty("visitId", visitId);
        obj.addProperty("reportType", reportType);
        obj.addProperty("reportContent", reportContent);
        request(new MessageProtocol(MessageProtocol.CMD_SAVE_REPORT, obj.toString()), onReply);
    }

    public void getDayXrays(int visitId, Consumer<MessageProtocol> onReply) {
        request(new MessageProtocol(MessageProtocol.CMD_GET_DAY_XRAYS, String.valueOf(visitId)), onReply);
    }

    public void getVisitById(int visitId, Consumer<MessageProtocol> onReply) {
        request(new MessageProtocol(MessageProtocol.CMD_GET_VISIT_BY_ID, String.valueOf(visitId)), onReply);
    }

    public void addXrayImage(XrayImage image, Consumer<MessageProtocol> onReply) {
        request(new MessageProtocol(MessageProtocol.CMD_ADD_XRAY, image.toJson()), onReply);
    }

    public void updateXrayImage(XrayImage image, Consumer<MessageProtocol> onReply) {
        request(new MessageProtocol(MessageProtocol.CMD_UPDATE_XRAY, image.toJson()), onReply);
    }

    public void deleteXrayImage(int xrayId, Consumer<MessageProtocol> onReply) {
        request(new MessageProtocol(MessageProtocol.CMD_DELETE_XRAY, String.valueOf(xrayId)), onReply);
    }

    private void sendRequest(MessageProtocol request) {
        if (!isConnected) {
            logger.warning("غير متصل بالسيرفر");
            return;
        }
        String jsonRequest = request.toJson();
        out.println(jsonRequest);
        out.flush();
        // PrintWriter يبتلع أخطاء الكتابة: بدون هذا الفحص يضيع الطلب بصمت
        // ويبقى المستخدم ينتظر رداً لن يصل أبداً
        if (out.checkError()) {
            logger.warning("فشل إرسال الطلب: " + request.getCommand());
            handleConnectionLost();
            return;
        }
        logger.debug("إرسال: " + request.getCommand());
    }

    // ============ دوال مساعدة ============

    private static Gson parseGson = new GsonBuilder().setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS").create();

    public static List<Patient> parsePatientsList(String jsonData) {
        return parseGson.fromJson(jsonData, new TypeToken<List<Patient>>(){}.getType());
    }

    public static Patient parsePatient(String jsonData) {
        return parseGson.fromJson(jsonData, Patient.class);
    }

    public static List<Visit> parseVisitsList(String jsonData) {
        return parseGson.fromJson(jsonData, new TypeToken<List<Visit>>(){}.getType());
    }

    public static Visit parseVisit(String jsonData) {
        return parseGson.fromJson(jsonData, Visit.class);
    }

    public static List<XrayImage> parseXrayImagesList(String jsonData) {
        return parseGson.fromJson(jsonData, new TypeToken<List<XrayImage>>(){}.getType());
    }

    public static List<DoctorReportRecord> parseDoctorReportList(String jsonData) {
        return parseGson.fromJson(jsonData, new TypeToken<List<DoctorReportRecord>>(){}.getType());
    }

    public static List<String> parseStringList(String jsonData) {
        return parseGson.fromJson(jsonData, new TypeToken<List<String>>(){}.getType());
    }

    public boolean isConnected() { return isConnected; }
    public boolean isReconnecting() { return isReconnecting; }
}
