import Foundation

enum DefaultCategories {
    static let otherExpenseId = "cat_expense_other"
    static let otherIncomeId = "cat_income_other"

    static let seeds: [CategoryRecord] = [
        CategoryRecord(id: "cat_expense_food", name: "餐饮", type: .expense, icon: "food", sortOrder: 1, archived: false),
        CategoryRecord(id: "cat_expense_transport", name: "交通", type: .expense, icon: "transport", sortOrder: 2, archived: false),
        CategoryRecord(id: "cat_expense_shopping", name: "购物", type: .expense, icon: "shopping", sortOrder: 3, archived: false),
        CategoryRecord(id: "cat_expense_daily", name: "日用", type: .expense, icon: "daily", sortOrder: 4, archived: false),
        CategoryRecord(id: "cat_expense_beauty", name: "美妆", type: .expense, icon: "beauty", sortOrder: 5, archived: false),
        CategoryRecord(id: "cat_expense_entertainment", name: "娱乐", type: .expense, icon: "entertainment", sortOrder: 6, archived: false),
        CategoryRecord(id: "cat_expense_medical", name: "医疗", type: .expense, icon: "medical", sortOrder: 7, archived: false),
        CategoryRecord(id: "cat_expense_education", name: "学习", type: .expense, icon: "education", sortOrder: 8, archived: false),
        CategoryRecord(id: otherExpenseId, name: "其他", type: .expense, icon: "other", sortOrder: 99, archived: false),

        CategoryRecord(id: "cat_income_salary", name: "工资", type: .income, icon: "salary", sortOrder: 1, archived: false),
        CategoryRecord(id: "cat_income_bonus", name: "奖金", type: .income, icon: "bonus", sortOrder: 2, archived: false),
        CategoryRecord(id: "cat_income_investment", name: "理财", type: .income, icon: "investment", sortOrder: 3, archived: false),
        CategoryRecord(id: otherIncomeId, name: "其他", type: .income, icon: "other", sortOrder: 99, archived: false)
    ]

    static func fallbackCategoryId(for type: TransactionType) -> String {
        switch type {
        case .income: return otherIncomeId
        default: return otherExpenseId
        }
    }

    static func inferredIcon(for name: String, type: TransactionType) -> String {
        if name.contains("咖啡") || name.contains("奶茶") || name.contains("饮品") { return "coffee" }
        if name.contains("餐") || name.contains("食") || name.contains("饭") || name.contains("吃") || name.contains("外卖") { return "food" }
        if name.contains("交通") || name.contains("地铁") || name.contains("公交") || name.contains("打车") || name.contains("出行") { return "transport" }
        if name.contains("衣") || name.contains("服") || name.contains("鞋") || name.contains("帽") { return "clothing" }
        if name.contains("美妆") || name.contains("护肤") || name.contains("化妆") { return "beauty" }
        if name.contains("购") || name.contains("买") || name.contains("百货") { return "shopping" }
        if name.contains("日用") || name.contains("家居") { return "daily" }
        if name.contains("房") || name.contains("租") || name.contains("水电") || name.contains("物业") { return "housing" }
        if name.contains("话费") || name.contains("网费") || name.contains("通讯") || name.contains("流量") { return "communication" }
        if name.contains("娱乐") || name.contains("电影") || name.contains("游戏") || name.contains("演出") { return "entertainment" }
        if name.contains("学习") || name.contains("书") || name.contains("教育") || name.contains("课程") { return "education" }
        if name.contains("医") || name.contains("药") || name.contains("健康") { return "medical" }
        if name.contains("旅") || name.contains("酒店") || name.contains("机票") { return "travel" }
        if name.contains("礼") || name.contains("红包") { return "gift" }
        if name.contains("工资") || name.contains("薪") { return "salary" }
        if name.contains("奖金") || name.contains("绩效") { return "bonus" }
        if name.contains("理财") || name.contains("收益") || name.contains("基金") { return "investment" }
        return (type == .reimbursement || type == .reimbursementRecord) ? "reimbursement" : "other"
    }
}
