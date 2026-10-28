package com.example.recordexpenses.model;

import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** 账单票据图片（v8）：记账时附加的图片 URI，按账单 id 关联。 */
@Entity(tableName = "expense_images", indices = {
        @Index(value = {"expenseId"})
})
public class ExpenseImage {
    @PrimaryKey(autoGenerate = true)
    private long id;

    private long expenseId;
    private String uri;
    private int sortOrder;
    private String createdAt;

    public ExpenseImage(long expenseId, String uri, int sortOrder, String createdAt) {
        this.expenseId = expenseId;
        this.uri = uri;
        this.sortOrder = sortOrder;
        this.createdAt = createdAt;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getExpenseId() {
        return expenseId;
    }

    public void setExpenseId(long expenseId) {
        this.expenseId = expenseId;
    }

    public String getUri() {
        return uri;
    }

    public void setUri(String uri) {
        this.uri = uri;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
