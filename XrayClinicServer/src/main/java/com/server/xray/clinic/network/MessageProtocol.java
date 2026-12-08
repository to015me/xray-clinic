package com.server.xray.clinic.network;

public class MessageProtocol {
    private String command;
    private String data;
    private boolean success;
    private String message;
    /** رقم الطلب من العميل — يُعاد كما هو في الرد ليصل إلى النافذة التي طلبته وحدها. */
    private String requestId;
    /** في رد الخطأ: الأمر الذي فشل. */
    private String requestCommand;

    public MessageProtocol() {}
    
    public MessageProtocol(String command, String data) {
        this.command = command;
        this.data = data;
        this.success = true;
        this.message = "";
    }
    
    // Getters and Setters
    public String getCommand() { return command; }
    public void setCommand(String command) { this.command = command; }
    
    public String getData() { return data; }
    public void setData(String data) { this.data = data; }
    
    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }
    
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }

    public String getRequestCommand() { return requestCommand; }
    public void setRequestCommand(String requestCommand) { this.requestCommand = requestCommand; }

    // تحويل إلى JSON للإرسال
    public String toJson() {
        return createGson().toJson(this);
    }
    
    // إنشاء من JSON
    public static MessageProtocol fromJson(String json) {
        return createGson().fromJson(json, MessageProtocol.class);
    }
    
    // Gson خيط-آمن (thread-safe) — ننشئه مرة واحدة بدلاً من إنشائه لكل رسالة
    private static final com.google.gson.Gson GSON = new com.google.gson.GsonBuilder()
        .setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS")
        .create();

    private static com.google.gson.Gson createGson() {
        return GSON;
    }
    
    // ============ أوامر المرضى ============
    public static final String CMD_GET_ALL_PATIENTS = "GET_ALL_PATIENTS";
    public static final String CMD_GET_TODAY_PATIENTS = "GET_TODAY_PATIENTS";
    public static final String CMD_SEARCH_PATIENTS = "SEARCH_PATIENTS";
    public static final String CMD_ADD_PATIENT = "ADD_PATIENT";
    public static final String CMD_UPDATE_PATIENT = "UPDATE_PATIENT";
    public static final String CMD_DELETE_PATIENT = "DELETE_PATIENT";
    public static final String CMD_GET_PATIENT_BY_ID = "GET_PATIENT_BY_ID";
    public static final String CMD_FIND_DUPLICATE = "FIND_DUPLICATE";
    public static final String CMD_FIND_BY_NUMBER = "FIND_BY_NUMBER";
    
    // ============ أوامر الزيارات ============
    public static final String CMD_ADD_VISIT = "ADD_VISIT";
    public static final String CMD_DELETE_VISIT = "DELETE_VISIT";
    public static final String CMD_GET_VISITS_BY_PATIENT = "GET_VISITS_BY_PATIENT";
    public static final String CMD_GET_VISIT_SUMMAS = "GET_VISIT_SUMMAS";
    
    // ============ أوامر صور الأشعة ============
    public static final String CMD_ADD_XRAY = "ADD_XRAY";
    public static final String CMD_UPDATE_XRAY = "UPDATE_XRAY";
    public static final String CMD_DELETE_XRAY = "DELETE_XRAY";
    public static final String CMD_GET_XRAYS_BY_VISIT = "GET_XRAYS_BY_VISIT";
    /** كل صور المريض في يوم الزيارة — لإيصال دفع واحد يجمع زيارات اليوم. */
    public static final String CMD_GET_DAY_XRAYS = "GET_DAY_XRAYS";
    
    // ============ أوامر أنواع الصور ============
    public static final String CMD_GET_IMAGE_TYPES = "GET_IMAGE_TYPES";
    public static final String CMD_ADD_IMAGE_TYPE = "ADD_IMAGE_TYPE";
    
    // ============ أوامر الأطباء/المراكز ============
    public static final String CMD_GET_DOCTOR_CENTERS = "GET_DOCTOR_CENTERS";
    public static final String CMD_ADD_DOCTOR_CENTER = "ADD_DOCTOR_CENTER";
    
    // ============ أوامر التقارير ============
    public static final String CMD_SAVE_REPORT = "SAVE_REPORT";
    public static final String CMD_GET_REPORT = "GET_REPORT";
    public static final String CMD_GET_DOCTOR_NAMES = "GET_DOCTOR_NAMES";
    public static final String CMD_GET_DOCTOR_REPORTS = "GET_DOCTOR_REPORTS";
    
    // ============ أوامر الزيارات الإضافية ============
    public static final String CMD_GET_VISIT_BY_ID = "GET_VISIT_BY_ID";
    
    // ============ أوامر القوائم المرجعية ============
    public static final String CMD_LOOKUP_GET = "LOOKUP_GET";
    public static final String CMD_LOOKUP_ADD = "LOOKUP_ADD";
    public static final String CMD_LOOKUP_DELETE = "LOOKUP_DELETE";
    public static final String CMD_LOOKUP_RENAME = "LOOKUP_RENAME";
    
    // ============ أوامر الإشعارات ============
    public static final String CMD_NOTIFY_DATA_CHANGED = "NOTIFY_DATA_CHANGED";
    
    // ============ أوامر قالب التقارير ============
    public static final String CMD_GET_ALL_TEMPLATES = "GET_ALL_TEMPLATES";
    public static final String CMD_ADD_TEMPLATE = "ADD_TEMPLATE";
    public static final String CMD_UPDATE_TEMPLATE = "UPDATE_TEMPLATE";
    public static final String CMD_DELETE_TEMPLATE = "DELETE_TEMPLATE";
    
    // ============ أوامر عامة ============
    // نبضة للتحقق من أن الاتصال حيّ فعلاً: بدونها يبقى socket نصف-مفتوح
    // يبدو متصلاً للأبد بينما لا يصل أي طلب إلى السيرفر.
    public static final String CMD_PING = "PING";
    public static final String CMD_PONG = "PONG";
    public static final String CMD_ERROR = "ERROR";
}