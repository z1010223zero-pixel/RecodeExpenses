package com.example.recordexpenses.dao;

/** 历史常用备注频率投影（Room 按字段名匹配列）。 */
public class NoteFrequency {
    public String note;
    public String category;
    public int useCount;
    public long lastUsedAt;
}
