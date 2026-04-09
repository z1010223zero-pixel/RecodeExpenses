package com.example.recordexpenses.model;

import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

@Entity(tableName = "categories")
public class Category {
    @PrimaryKey(autoGenerate = true)
    private long id;
    
    private String name;
    private int type; // 0: 支出分类, 1: 收入分类
    private int iconResId;
    private int sortOrder;
    
    @Ignore
    public Category(String name, int type, int iconResId) {
        this(name, type, iconResId, 0);
    }

    public Category(String name, int type, int iconResId, int sortOrder) {
        this.name = name;
        this.type = type;
        this.iconResId = iconResId;
        this.sortOrder = sortOrder;
    }
    
    public long getId() {
        return id;
    }
    
    public void setId(long id) {
        this.id = id;
    }
    
    public String getName() {
        return name;
    }
    
    public void setName(String name) {
        this.name = name;
    }
    
    public int getType() {
        return type;
    }
    
    public void setType(int type) {
        this.type = type;
    }
    
    public int getIconResId() {
        return iconResId;
    }
    
    public void setIconResId(int iconResId) {
        this.iconResId = iconResId;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }
}
