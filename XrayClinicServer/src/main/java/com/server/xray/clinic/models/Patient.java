package com.server.xray.clinic.models;

import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.Calendar;

public class Patient {
    private int id;
    private String patientName;
    private String patientNumber;
    private String fatherName;
    private String motherName;
    private String birthDate;
    private String bloodType;
    private String nationalId;
    private String phone;
    private String address;
    private Timestamp createdAt;

    // Getters and Setters
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    /**
     * رقم المريض الخاص بالعيادة، يُدخل يدوياً ويطابق الأرشفة الورقية.
     *
     * مستقل تماماً عن {@link #getId()}: الأخير مفتاح داخلي تولّده قاعدة
     * البيانات ولا تتحكم العيادة بقيمته، وهذا رقم تختاره الموظفة.
     *
     * @return null أو نص فارغ إن لم يُسجّل — الحقل اختياري
     */
    public String getPatientNumber() { return patientNumber; }
    public void setPatientNumber(String patientNumber) { this.patientNumber = patientNumber; }
    public String getPatientName() { return patientName; }
    public void setPatientName(String patientName) { this.patientName = patientName; }
    public String getFatherName() { return fatherName; }
    public void setFatherName(String fatherName) { this.fatherName = fatherName; }
    public String getMotherName() { return motherName; }
    public void setMotherName(String motherName) { this.motherName = motherName; }
    public String getBirthDate() { return birthDate; }
    public void setBirthDate(String birthDate) { this.birthDate = birthDate; }

    /**
     * العمر نصّاً بالسنوات والأشهر والأيام، مثل «35 سنة و4 أشهر و12 يوماً».
     *
     * يُفضَّل على {@link #getAge()} في كل مواضع العرض: الأخيرة تُرجع عدد السنوات
     * صحيحاً، فالرضيع يصير 0 ويختفي عمره تماماً من التقرير الطبي — وهو أهم ما
     * يحتاجه الطبيب في صور الأطفال.
     *
     * @return نص فارغ إن لم يكن تاريخ الميلاد مسجّلاً
     */
    public String getAgeText() {
        return com.server.xray.clinic.utils.AgeFormat.describe(birthDate);
    }

    public int getAge() {
        if (birthDate == null || birthDate.isEmpty()) return 0;
        try {
            java.util.Date date = new SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).parse(birthDate);
            Calendar cal = Calendar.getInstance();
            Calendar birthCal = Calendar.getInstance();
            birthCal.setTime(date);
            int age = cal.get(Calendar.YEAR) - birthCal.get(Calendar.YEAR);
            if (cal.get(Calendar.MONTH) < birthCal.get(Calendar.MONTH) ||
                (cal.get(Calendar.MONTH) == birthCal.get(Calendar.MONTH) &&
                 cal.get(Calendar.DAY_OF_MONTH) < birthCal.get(Calendar.DAY_OF_MONTH))) {
                age--;
            }
            return age;
        } catch (Exception e) {
            return 0;
        }
    }
    public String getBloodType() { return bloodType; }
    public void setBloodType(String bloodType) { this.bloodType = bloodType; }
    public String getNationalId() { return nationalId; }
    public void setNationalId(String nationalId) { this.nationalId = nationalId; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
    
    public static Patient fromJson(String json) {
        return createGson().fromJson(json, Patient.class);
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