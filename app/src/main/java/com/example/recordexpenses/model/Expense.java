package com.example.recordexpenses.model;

import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;
import com.example.recordexpenses.domain.MoneyMath;

import java.util.Date;

@Entity(tableName = "expenses", indices = {
        @Index(value = {"ledgerId", "date"}),
        @Index(value = {"ledgerId", "type", "date"})
})
public class Expense {
    @PrimaryKey(autoGenerate = true)
    private long id;

    private long ledgerId;
    private String category;
    private long amountCents;
    private int type; // 0: 支出, 1: 收入, 2: 转账
    private Date date;
    private String note;
    private String accountName;
    private String source;
    private String status;
    private String createdAt;
    private String updatedAt;
    private Long toLedgerId; // 仅转账（type=2）：转入账本；v7 新增可空列
    private String tags; // 标签，逗号分隔；v8 新增可空列

    public Expense() {}

    @Ignore
    public Expense(String category, double amount, int type, Date date, String note) {
        this(1L, category, amount, type, date, note, "", "manual", "confirmed", null, null);
    }

    /**
     * 全参构造。位置参数顺序：ledgerId, category, amount, type, date, note,
     * accountName, source, status, createdAt, updatedAt。
     */
    @Ignore
    public Expense(long ledgerId, String category, double amount, int type, Date date, String note,
                   String accountName, String source, String status, String createdAt, String updatedAt) {
        this.ledgerId = ledgerId;
        this.category = category;
        setAmount(amount);
        this.type = type;
        this.date = date;
        this.note = note;
        this.accountName = accountName;
        this.source = source;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public long getId() {
        return id;
    }

    public Long getToLedgerId() {
        return toLedgerId;
    }

    public void setToLedgerId(Long toLedgerId) {
        this.toLedgerId = toLedgerId;
    }

    public String getTags() {
        return tags;
    }

    public void setTags(String tags) {
        this.tags = tags;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getLedgerId() {
        return ledgerId;
    }

    public void setLedgerId(long ledgerId) {
        this.ledgerId = ledgerId;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public double getAmount() {
        return MoneyMath.fromCents(amountCents);
    }

    public void setAmount(double amount) {
        if (!Double.isFinite(amount)) throw new IllegalArgumentException("金额无效");
        amountCents = MoneyMath.toCents(amount);
    }

    public long getAmountCents() {
        return amountCents;
    }

    public void setAmountCents(long amountCents) {
        this.amountCents = amountCents;
    }

    public int getType() {
        return type;
    }

    public void setType(int type) {
        this.type = type;
    }

    public Date getDate() {
        return date;
    }

    public void setDate(Date date) {
        this.date = date;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getAccountName() {
        return accountName;
    }

    public void setAccountName(String accountName) {
        this.accountName = accountName;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }
}
