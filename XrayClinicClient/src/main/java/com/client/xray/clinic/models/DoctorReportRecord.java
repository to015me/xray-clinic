package com.client.xray.clinic.models;

public class DoctorReportRecord {
    private int visitId;
    private int patientId;
    private String patientName;
    private String fatherName;
    private String motherName;
    private String birthDate;
    private String visitDate;
    private String reportType;
    private String reportContent;
    private String doctorName;

    public int getVisitId() { return visitId; }

    public int getPatientId() { return patientId; }

    public String getPatientName() { return patientName; }

    public String getFatherName() { return fatherName; }

    public String getMotherName() { return motherName; }

    public String getBirthDate() { return birthDate; }

    public String getVisitDate() { return visitDate; }

    public String getReportType() { return reportType; }

    public String getReportContent() { return reportContent; }

    public String getDoctorName() { return doctorName; }

    public boolean hasReport() {
        return reportContent != null && !reportContent.trim().isEmpty();
    }
}
