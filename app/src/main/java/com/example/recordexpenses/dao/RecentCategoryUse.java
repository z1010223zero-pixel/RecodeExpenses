package com.example.recordexpenses.dao;

import java.util.Date;

/** 最近使用类目查询的投影行（Room 按字段名匹配列）。 */
public class RecentCategoryUse {
    public String category;
    public Date lastUsedAt;
}
