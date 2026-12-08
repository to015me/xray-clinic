package com.server.xray.clinic.models;

import java.sql.Timestamp;
import java.text.SimpleDateFormat;

public class Visit {
    private int id;
    private int patientId;
    private Timestamp createdAt;
    private String reportType;
    private String reportContent;

    private static final ThreadLocal<SimpleDateFormat> DATE_FMT =
        ThreadLocal.withInitial(() -> new SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT));
    private static final ThreadLocal<SimpleDateFormat> TIME_FMT =
        ThreadLocal.withInitial(() -> new SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT));

    // Getters and Setters
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    
    public int getPatientId() { return patientId; }
    public void setPatientId(int patientId) { this.patientId = patientId; }
    
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
    
    public String getReportType() { return reportType; }
    public void setReportType(String reportType) { this.reportType = reportType; }
    
    public String getReportContent() { return reportContent; }
    public void setReportContent(String reportContent) { this.reportContent = reportContent; }
    
    public String getVisitDate() { 
        if (createdAt == null) return "";
        return DATE_FMT.get().format(createdAt);
    }
    public String getVisitTime() { 
        if (createdAt == null) return "";
        return TIME_FMT.get().format(createdAt);
    }
    
    public static Visit fromJson(String json) {
        return createGson().fromJson(json, Visit.class);
    }
    
    // نسخة واحدة مشتركة: بناء Gson يعيد إنشاء سلسلة المحوّلات كاملة،
    // وكان يتكرّر مع كل رسالة تُرسَل أو تُستقبَل. Gson آمن للاستخدام المتزامن.
    private static final com.google.gson.Gson GSON = new com.google.gson.GsonBuilder()
        .setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS")
        .create();

    private static com.google.gson.Gson createGson() {
        return GSON;
    }
}