package date.shiverlight.balance.data

import date.shiverlight.balance.domain.CategoryRecord
import date.shiverlight.balance.domain.TransactionType

object DefaultCategories {
    const val OTHER_EXPENSE_ID = "cat_expense_other"
    const val OTHER_INCOME_ID = "cat_income_other"

    val seeds: List<CategoryRecord> = listOf(
        CategoryRecord("cat_expense_food", "餐饮", TransactionType.EXPENSE, "food", 1, false),
        CategoryRecord("cat_expense_transport", "交通", TransactionType.EXPENSE, "transport", 2, false),
        CategoryRecord("cat_expense_shopping", "购物", TransactionType.EXPENSE, "shopping", 3, false),
        CategoryRecord("cat_expense_daily", "日用", TransactionType.EXPENSE, "daily", 4, false),
        CategoryRecord("cat_expense_beauty", "美妆", TransactionType.EXPENSE, "beauty", 5, false),
        CategoryRecord("cat_expense_entertainment", "娱乐", TransactionType.EXPENSE, "entertainment", 6, false),
        CategoryRecord("cat_expense_medical", "医疗", TransactionType.EXPENSE, "medical", 7, false),
        CategoryRecord("cat_expense_education", "学习", TransactionType.EXPENSE, "education", 8, false),
        CategoryRecord(OTHER_EXPENSE_ID, "其他", TransactionType.EXPENSE, "other", 99, false),

        CategoryRecord("cat_income_salary", "工资", TransactionType.INCOME, "salary", 1, false),
        CategoryRecord("cat_income_bonus", "奖金", TransactionType.INCOME, "bonus", 2, false),
        CategoryRecord("cat_income_investment", "理财", TransactionType.INCOME, "investment", 3, false),
        CategoryRecord(OTHER_INCOME_ID, "其他", TransactionType.INCOME, "other", 99, false)
    )

    fun fallbackCategoryId(type: TransactionType): String = when (type) {
        TransactionType.INCOME -> OTHER_INCOME_ID
        else -> OTHER_EXPENSE_ID
    }

    fun inferredIcon(name: String, type: TransactionType): String = when {
        "咖啡" in name || "奶茶" in name || "饮品" in name -> "coffee"
        "餐" in name || "食" in name || "饭" in name || "吃" in name || "外卖" in name -> "food"
        "交通" in name || "地铁" in name || "公交" in name || "打车" in name || "出行" in name -> "transport"
        "衣" in name || "服" in name || "鞋" in name || "帽" in name -> "clothing"
        "美妆" in name || "护肤" in name || "化妆" in name -> "beauty"
        "购" in name || "买" in name || "百货" in name -> "shopping"
        "日用" in name || "家居" in name -> "daily"
        "房" in name || "租" in name || "水电" in name || "物业" in name -> "housing"
        "话费" in name || "网费" in name || "通讯" in name || "流量" in name -> "communication"
        "娱乐" in name || "电影" in name || "游戏" in name || "演出" in name -> "entertainment"
        "学习" in name || "书" in name || "教育" in name || "课程" in name -> "education"
        "医" in name || "药" in name || "健康" in name -> "medical"
        "旅" in name || "酒店" in name || "机票" in name -> "travel"
        "礼" in name || "红包" in name -> "gift"
        "工资" in name || "薪" in name -> "salary"
        "奖金" in name || "绩效" in name -> "bonus"
        "理财" in name || "收益" in name || "基金" in name -> "investment"
        type == TransactionType.REIMBURSEMENT || type == TransactionType.REIMBURSEMENT_RECORD -> "reimbursement"
        else -> "other"
    }
}
