package com.roamcity.ai.data.model;

import java.io.Serializable;

public class NoteComment implements Serializable {
    public long id;
    public String noteId;
    public String author;
    public String content;
    public String time;
}
