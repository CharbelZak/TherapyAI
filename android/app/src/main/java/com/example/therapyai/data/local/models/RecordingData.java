package com.example.therapyai.data.local.models;

import java.util.ArrayList;
import java.io.Serializable;

public class RecordingData extends SessionData implements Serializable {
    private static final long serialVersionUID = 3L;
    private String rawAudioFilePath;
    private ArrayList<NoteCard> noteCards;

//    public RecordingData(SessionData sessionData, String audioFilePath, ArrayList<NoteCard> notes) {
//        super.setPatientId(sessionData.getPatientId());
//        super.setPatientEmail(sessionData.getPatientEmail());
//        super.setDate(sessionData.getDate());
//        super.setTherapistId(sessionData.getTherapistId());
//        super.setTherapistEmail(sessionData.getTherapistEmail());
//
//        this.audioFilePath = audioFilePath;
//        this.notes = notes;
//    }

    public RecordingData(String rawAudioFilePath, ArrayList<NoteCard> noteCards) {
        this.rawAudioFilePath = rawAudioFilePath;
        this.noteCards = noteCards != null ? noteCards : new ArrayList<>();
    }

    public String getRawAudioFilePath() {
        return rawAudioFilePath;
    }

    public void setRawAudioFilePath(String rawAudioFilePath) {
        this.rawAudioFilePath = rawAudioFilePath;
    }

    public ArrayList<NoteCard> getNoteCards() {
        return noteCards;
    }

    public void setNoteCards(ArrayList<NoteCard> noteCards) {
        this.noteCards = noteCards;
    }
}