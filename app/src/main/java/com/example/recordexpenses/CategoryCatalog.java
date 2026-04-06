package com.example.recordexpenses;

import com.example.recordexpenses.model.Category;

import java.util.ArrayList;
import java.util.List;

public final class CategoryCatalog {

    private CategoryCatalog() {
    }

    public static List<Category> getCategoriesForType(int type) {
        List<Category> categories = new ArrayList<>();
        if (type == 0) {
            categories.add(new Category("餐饮", 0, R.drawable.ic_category_food));
            categories.add(new Category("购物", 0, R.drawable.ic_category_shopping));
            categories.add(new Category("交通", 0, R.drawable.ic_category_transport));
            categories.add(new Category("日用", 0, android.R.drawable.ic_menu_edit));
            categories.add(new Category("蔬菜", 0, android.R.drawable.ic_menu_crop));
            categories.add(new Category("水果", 0, android.R.drawable.ic_menu_compass));
            categories.add(new Category("零食", 0, android.R.drawable.ic_menu_gallery));
            categories.add(new Category("娱乐", 0, android.R.drawable.ic_menu_search));
            categories.add(new Category("通讯", 0, android.R.drawable.ic_menu_call));
            categories.add(new Category("服饰", 0, android.R.drawable.ic_menu_gallery));
            categories.add(new Category("美容", 0, android.R.drawable.ic_menu_camera));
            categories.add(new Category("住房", 0, android.R.drawable.ic_menu_myplaces));
            categories.add(new Category("居家", 0, android.R.drawable.ic_menu_manage));
            categories.add(new Category("孩子", 0, android.R.drawable.ic_menu_help));
            categories.add(new Category("长辈", 0, android.R.drawable.ic_menu_manage));
            categories.add(new Category("社交", 0, android.R.drawable.ic_menu_share));
            categories.add(new Category("旅行", 0, android.R.drawable.ic_menu_compass));
            categories.add(new Category("烟酒", 0, android.R.drawable.ic_menu_info_details));
            categories.add(new Category("数码", 0, android.R.drawable.ic_menu_view));
            categories.add(new Category("汽车", 0, android.R.drawable.ic_menu_manage));
            categories.add(new Category("医疗", 0, android.R.drawable.ic_menu_info_details));
            categories.add(new Category("书籍", 0, android.R.drawable.ic_menu_agenda));
            categories.add(new Category("学习", 0, android.R.drawable.ic_menu_info_details));
            categories.add(new Category("宠物", 0, android.R.drawable.ic_menu_help));
            categories.add(new Category("礼金", 0, android.R.drawable.ic_menu_send));
            categories.add(new Category("礼物", 0, android.R.drawable.ic_menu_share));
            categories.add(new Category("办公", 0, android.R.drawable.ic_menu_edit));
            categories.add(new Category("维修", 0, android.R.drawable.ic_menu_manage));
            categories.add(new Category("运动", 0, android.R.drawable.ic_menu_compass));
            categories.add(new Category("其他", 0, android.R.drawable.ic_menu_more));
        } else {
            categories.add(new Category("工资", 1, android.R.drawable.ic_menu_info_details));
            categories.add(new Category("奖金", 1, android.R.drawable.star_big_on));
            categories.add(new Category("兼职", 1, android.R.drawable.ic_menu_agenda));
            categories.add(new Category("理财", 1, android.R.drawable.ic_menu_sort_by_size));
            categories.add(new Category("报销", 1, android.R.drawable.ic_menu_edit));
            categories.add(new Category("退款", 1, android.R.drawable.ic_menu_info_details));
            categories.add(new Category("礼金", 1, android.R.drawable.ic_menu_send));
            categories.add(new Category("其他", 1, android.R.drawable.ic_menu_more));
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
}
