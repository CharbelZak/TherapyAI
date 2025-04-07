package com.example.therapyai.data.local.models;

import java.io.Serializable;
public class SessionData implements Serializable {
    private static final long serialVersionUID = 2L;
    private String patientId;
    private String patientEmail;
    private String patientDateOfBirth;
    private String date;
    private String therapistId;
    private String therapistEmail;

    public SessionData() {
    }

    public SessionData(String decryptedData,
                       String delimiter,
                       String date,
                       String therapistId,
                       String therapistEmail) {
        String[] data = decryptedData.split(delimiter);
        this.patientId = data[0];
        this.patientEmail = data[1];
        this.patientDateOfBirth = data[2];
        this.date = date;
        this.therapistId = therapistId;
        this.therapistEmail = therapistEmail;
    }
    public String getPatientId() {
        return patientId;
    }

    public void setPatientId(String patientId) {
        this.patientId = patientId;
    }

    public String getPatientEmail() {
        return patientEmail;
    }

    public void setPatientEmail(String patientEmail) {
        this.patientEmail = patientEmail;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public String getTherapistId() {
        return therapistId;
    }

    public void setTherapistId(String therapistId) {
        this.therapistId = therapistId;
    }

    public String getTherapistEmail() {
        return therapistEmail;
    }

    public void setTherapistEmail(String therapistEmail) {
        this.therapistEmail = therapistEmail;
    }

    public String getPatientDateOfBirth() {
        return patientDateOfBirth;
    }

    public void setPatientDateOfBirth(String patientDateOfBirth) {
        this.patientDateOfBirth = patientDateOfBirth;
    }


}
