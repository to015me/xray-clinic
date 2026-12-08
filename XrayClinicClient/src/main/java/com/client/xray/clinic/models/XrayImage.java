package com.client.xray.clinic.models;

import java.math.BigDecimal;
import java.sql.Timestamp;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

public class XrayImage {
    private int id;
    private int visitId;
    private String imageName;
    private String device;
    private String doctorName;
    private String supervisor;
    private BigDecimal price;
    private BigDecimal paid;
    private String center;
    private String notes;
    private Timestamp createdAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public int getVisitId() { return visitId; }
    public void setVisitId(int visitId) { this.visitId = visitId; }

    public String getImageName() { return imageName; }
    public void setImageName(String imageName) { this.imageName = imageName; }
    public String getDevice() { return device; }
    public void setDevice(String device) { this.device = device; }
    public String getDoctorName() { return doctorName; }
    public void setDoctorName(String doctorName) { this.doctorName = doctorName; }
    public String getSupervisor() { return supervisor; }
    public void setSupervisor(String supervisor) { this.supervisor = supervisor; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public BigDecimal getPaid() { return paid; }
    public void setPaid(BigDecimal paid) { this.paid = paid; }

    public BigDecimal getRemaining() {
        if (price != null && paid != null) {
            return price.subtract(paid);
        }
        return BigDecimal.ZERO;
    }

    public void setCenter(String center) { this.center = center; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public Timestamp getImageDate() { return createdAt; }
    public void setImageDate(Timestamp imageDate) { this.createdAt = imageDate; }

    // نسخة واحدة مشتركة: بناء Gson يعيد إنشاء سلسلة المحوّلات كاملة،
    // وكان يتكرّر مع كل رسالة تُرسَل أو تُستقبَل. Gson آمن للاستخدام المتزامن.
    private static final Gson GSON = new GsonBuilder()
        .setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS")
        .create();

    public String toJson() {
        Gson gson = GSON;
        JsonObject obj = gson.toJsonTree(this).getAsJsonObject();
        obj.addProperty("remaining", getRemaining());
        return obj.toString();
    }
}
