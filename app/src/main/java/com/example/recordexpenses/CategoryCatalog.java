package com.example.recordexpenses;

import com.example.recordexpenses.model.Category;

import java.util.ArrayList;
import java.util.List;

public final class CategoryCatalog {

    private static final int[][] ICON_OPTIONS = new int[][]{
            {R.string.icon_food, R.drawable.ic_category_food},
            {R.string.icon_shopping, R.drawable.ic_category_shopping},
            {R.string.icon_transport, R.drawable.ic_category_transport},
            {R.string.icon_edit, android.R.drawable.ic_menu_edit},
            {R.string.icon_crop, android.R.drawable.ic_menu_crop},
            {R.string.icon_compass, android.R.drawable.ic_menu_compass},
            {R.string.icon_gallery, android.R.drawable.ic_menu_gallery},
            {R.string.icon_search, android.R.drawable.ic_menu_search},
            {R.string.icon_call, android.R.drawable.ic_menu_call},
            {R.string.icon_camera, android.R.drawable.ic_menu_camera},
            {R.string.icon_home, android.R.drawable.ic_menu_myplaces},
            {R.string.icon_manage, android.R.drawable.ic_menu_manage},
            {R.string.icon_help, android.R.drawable.ic_menu_help},
            {R.string.icon_share, android.R.drawable.ic_menu_share},
            {R.string.icon_info, android.R.drawable.ic_menu_info_details},
            {R.string.icon_view, android.R.drawable.ic_menu_view},
            {R.string.icon_agenda, android.R.drawable.ic_menu_agenda},
            {R.string.icon_send, android.R.drawable.ic_menu_send},
            {R.string.icon_sort, android.R.drawable.ic_menu_sort_by_size},
            {R.string.icon_star, android.R.drawable.star_big_on},
            {R.string.icon_more, android.R.drawable.ic_menu_more}
    };

    private CategoryCatalog() {
    }

    public static List<Category> getCategoriesForType(int type) {
        List<Category> categories = new ArrayList<>();
        if (type == 0) {
            categories.add(new Category("餐饮", 0, R.drawable.ic_category_food, 0));
            categories.add(new Category("购物", 0, R.drawable.ic_category_shopping, 1));
            categories.add(new Category("交通", 0, R.drawable.ic_category_transport, 2));
            categories.add(new Category("日用", 0, android.R.drawable.ic_menu_edit, 3));
            categories.add(new Category("蔬菜", 0, android.R.drawable.ic_menu_crop, 4));
            categories.add(new Category("水果", 0, android.R.drawable.ic_menu_compass, 5));
            categories.add(new Category("零食", 0, android.R.drawable.ic_menu_gallery, 6));
            categories.add(new Category("娱乐", 0, android.R.drawable.ic_menu_search, 7));
            categories.add(new Category("通讯", 0, android.R.drawable.ic_menu_call, 8));
            categories.add(new Category("服饰", 0, android.R.drawable.ic_menu_gallery, 9));
            categories.add(new Category("美容", 0, android.R.drawable.ic_menu_camera, 10));
            categories.add(new Category("住房", 0, android.R.drawable.ic_menu_myplaces, 11));
            categories.add(new Category("居家", 0, android.R.drawable.ic_menu_manage, 12));
            categories.add(new Category("孩子", 0, android.R.drawable.ic_menu_help, 13));
            categories.add(new Category("长辈", 0, android.R.drawable.ic_menu_manage, 14));
            categories.add(new Category("社交", 0, android.R.drawable.ic_menu_share, 15));
            categories.add(new Category("旅行", 0, android.R.drawable.ic_menu_compass, 16));
            categories.add(new Category("烟酒", 0, android.R.drawable.ic_menu_info_details, 17));
            categories.add(new Category("数码", 0, android.R.drawable.ic_menu_view, 18));
            categories.add(new Category("汽车", 0, android.R.drawable.ic_menu_manage, 19));
            categories.add(new Category("医疗", 0, android.R.drawable.ic_menu_info_details, 20));
            categories.add(new Category("书籍", 0, android.R.drawable.ic_menu_agenda, 21));
            categories.add(new Category("学习", 0, android.R.drawable.ic_menu_info_details, 22));
            categories.add(new Category("宠物", 0, android.R.drawable.ic_menu_help, 23));
            categories.add(new Category("礼金", 0, android.R.drawable.ic_menu_send, 24));
            categories.add(new Category("礼物", 0, android.R.drawable.ic_menu_share, 25));
            categories.add(new Category("办公", 0, android.R.drawable.ic_menu_edit, 26));
            categories.add(new Category("维修", 0, android.R.drawable.ic_menu_manage, 27));
            categories.add(new Category("运动", 0, android.R.drawable.ic_menu_compass, 28));
            categories.add(new Category("其他", 0, android.R.drawable.ic_menu_more, 29));
        } else {
            categories.add(new Category("工资", 1, android.R.drawable.ic_menu_info_details, 0));
            categories.add(new Category("奖金", 1, android.R.drawable.star_big_on, 1));
            categories.add(new Category("兼职", 1, android.R.drawable.ic_menu_agenda, 2));
            categories.add(new Category("理财", 1, android.R.drawable.ic_menu_sort_by_size, 3));
            categories.add(new Category("报销", 1, android.R.drawable.ic_menu_edit, 4));
            categories.add(new Category("退款", 1, android.R.drawable.ic_menu_info_details, 5));
            categories.add(new Category("礼金", 1, android.R.drawable.ic_menu_send, 6));
            categories.add(new Category("其他", 1, android.R.drawable.ic_menu_more, 7));
        }
        return categories;
    }

    public static int getIconForName(String categoryName) {
        for (Category category : getCategoriesForType(0)) {
            if (category.getName().equals(categoryName)) {
                return category.getIconResId();
            }
        }
        for (Category category : getCategoriesForType(1)) {
            if (category.getName().equals(categoryName)) {
                return category.getIconResId();
            }
        }
        return android.R.drawable.ic_menu_more;
    }

    /**
     * 默认分类在当前构建下的图标资源 ID；非默认分类返回 null（不做重映射）。
     * 用于修复老库中持久化的 iconResId 与当前构建资源表错位的问题。
     */
    public static Integer findDefaultIconId(String name, int type) {
        for (Category category : getCategoriesForType(type)) {
            if (category.getName().equals(name)) {
                return category.getIconResId();
            }
        }
        return null;
    }

    /**
     * 三个自定义分类图标（餐饮/购物/交通）的当前资源 ID 签名。
     * 自定义资源的 ID 会随构建漂移（系统图标 ID 恒定不受影响），
     * 签名变化即说明需要把库内默认分类的图标重同步到当前构建。
     */
    public static String customIconIdsSignature() {
        return R.drawable.ic_category_food + ","
                + R.drawable.ic_category_shopping + ","
                + R.drawable.ic_category_transport;
    }

    public static int[] getIconResIds() {
        int[] resIds = new int[ICON_OPTIONS.length];
        for (int i = 0; i < ICON_OPTIONS.length; i++) {
            resIds[i] = ICON_OPTIONS[i][1];
        }
        return resIds;
    }

    public static int getDefaultIconForType(int type) {
        return type == 0 ? R.drawable.ic_category_food : android.R.drawable.ic_menu_info_details;
    }

    public static int findIconIndex(int iconResId) {
        for (int i = 0; i < ICON_OPTIONS.length; i++) {
            if (ICON_OPTIONS[i][1] == iconResId) {
                return i;
            }
        }
        return 0;
    }

    public static String[] getIconLabels(android.content.Context context) {
        String[] labels = new String[ICON_OPTIONS.length];
        for (int i = 0; i < ICON_OPTIONS.length; i++) {
            labels[i] = context.getString(ICON_OPTIONS[i][0]);
        }
        return labels;
    }
}
