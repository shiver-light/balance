import Foundation

struct ImportRowError: Identifiable, Equatable, Sendable {
    let id = UUID()
    let index: Int // 1-based index in JSON array
    let key: String?
    let reason: String
}

struct ParsedImportItem: Equatable, Sendable {
    let id: String
    let date: Date
    let dateKey: String
    let type: TransactionType
    let amount: Int64
    let categoryName: String
    let remark: String?
    let hasReimbursement: Bool
    let sourceId: String?
}

struct ImportPreviewResult: Equatable, Sendable {
    let validItems: [ParsedImportItem]
    let duplicateCount: Int
    let errors: [ImportRowError]
    let latestImportedYearMonth: (year: Int, month: Int)?

    var validCount: Int { validItems.count }
    var errorCount: Int { errors.count }

    static func == (lhs: ImportPreviewResult, rhs: ImportPreviewResult) -> Bool {
        lhs.validItems == rhs.validItems &&
        lhs.duplicateCount == rhs.duplicateCount &&
        lhs.errors == rhs.errors &&
        lhs.latestImportedYearMonth?.year == rhs.latestImportedYearMonth?.year &&
        lhs.latestImportedYearMonth?.month == rhs.latestImportedYearMonth?.month
    }
}

enum JsonImportParser {
    private enum MoneyToken: Decodable {
        case decimal(Decimal)
        case string(String)

        init(from decoder: Decoder) throws {
            let container = try decoder.singleValueContainer()
            if let str = try? container.decode(String.self) {
                self = .string(str)
                return
            }
            if let dec = try? container.decode(Decimal.self) {
                self = .decimal(dec)
                return
            }
            throw DecodingError.typeMismatch(MoneyToken.self, .init(codingPath: decoder.codingPath, debugDescription: "Invalid money"))
        }

        func toCents() throws -> Int64 {
            switch self {
            case .string(let s):
                return try AmountParser.parseCents(fromDecimalString: s)
            case .decimal(let d):
                return try AmountParser.parseCents(from: d)
            }
        }
    }

    private struct RawRecord: Decodable {
        let key: String?
        let date: String?
        let category: String?
        let type: String?
        let money: MoneyToken?
        let currency: String?
        let remark: String?
        let hasbx: Int?
        let sourceid: String?
    }

    private struct FailableRawRecord: Decodable {
        let record: RawRecord?
        let failureReason: String?

        init(from decoder: Decoder) throws {
            do {
                self.record = try RawRecord(from: decoder)
                self.failureReason = nil
            } catch {
                self.record = nil
                self.failureReason = "字段格式无法解析"
            }
        }
    }

    static func stripUTF8BOM(_ data: Data) -> Data {
        if data.count >= 3 && data[0] == 0xEF && data[1] == 0xBB && data[2] == 0xBF {
            return data.subdata(in: 3..<data.count)
        }
        return data
    }

    static func parse(data: Data, existingTransactionIds: Set<String>) throws -> ImportPreviewResult {
        let cleanData = stripUTF8BOM(data)
        let rawList: [FailableRawRecord]
        do {
            rawList = try JSONDecoder().decode([FailableRawRecord].self, from: cleanData)
        } catch {
            throw NSError(domain: "BalanceImport", code: 1, userInfo: [NSLocalizedDescriptionKey: "JSON 文件结构无效，请确认顶层为账单数组"])
        }

        var seenKeysInFile = Set<String>()
        var validItems: [ParsedImportItem] = []
        var duplicateCount = 0
        var errors: [ImportRowError] = []
        var latestDate: Date?
        var latestDateKey: String?

        for (zeroIndex, wrapper) in rawList.enumerated() {
            let rowNumber = zeroIndex + 1
            guard let raw = wrapper.record else {
                errors.append(ImportRowError(index: rowNumber, key: nil, reason: wrapper.failureReason ?? "记录格式错误"))
                continue
            }

            let trimmedKey = raw.key?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            guard !trimmedKey.isEmpty else {
                errors.append(ImportRowError(index: rowNumber, key: nil, reason: "缺少 key 标识"))
                continue
            }

            if seenKeysInFile.contains(trimmedKey) || existingTransactionIds.contains(trimmedKey) {
                duplicateCount += 1
                continue
            }

            let currency = (raw.currency ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            guard currency == "CNY" else {
                let reason = currency.isEmpty ? "缺少币种字段" : "暂不支持币种 \(currency)（仅支持 CNY）"
                errors.append(ImportRowError(index: rowNumber, key: trimmedKey, reason: reason))
                continue
            }

            guard let rawType = raw.type?.trimmingCharacters(in: .whitespacesAndNewlines),
                  let mappedType = mapType(rawType) else {
                errors.append(ImportRowError(index: rowNumber, key: trimmedKey, reason: "未知账单类型：\(raw.type ?? "空")"))
                continue
            }

            guard let rawDate = raw.date, let parsedDate = DateHelper.parseImportDate(rawDate) else {
                errors.append(ImportRowError(index: rowNumber, key: trimmedKey, reason: "日期无效：\(raw.date ?? "空")"))
                continue
            }

            guard let moneyToken = raw.money else {
                errors.append(ImportRowError(index: rowNumber, key: trimmedKey, reason: "缺少金额字段"))
                continue
            }

            let cents: Int64
            do {
                cents = try moneyToken.toCents()
            } catch let err as AmountParser.ParseError {
                errors.append(ImportRowError(index: rowNumber, key: trimmedKey, reason: err.localizedDescription))
                continue
            } catch {
                errors.append(ImportRowError(index: rowNumber, key: trimmedKey, reason: "金额解析失败"))
                continue
            }

            let categoryName = raw.category?.trimmingCharacters(in: .whitespacesAndNewlines)
            let finalCategoryName = (categoryName?.isEmpty == false) ? categoryName! : "其他"
            let normalizedRemark = raw.remark?.trimmingCharacters(in: .whitespacesAndNewlines)
            let finalRemark = (normalizedRemark?.isEmpty == false) ? normalizedRemark : nil

            seenKeysInFile.insert(trimmedKey)
            let item = ParsedImportItem(
                id: trimmedKey,
                date: parsedDate.date,
                dateKey: parsedDate.dateKey,
                type: mappedType,
                amount: cents,
                categoryName: finalCategoryName,
                remark: finalRemark,
                hasReimbursement: (raw.hasbx ?? 0) != 0,
                sourceId: (raw.sourceid?.isEmpty == false) ? raw.sourceid : nil
            )
            validItems.append(item)

            if latestDate == nil || parsedDate.date > latestDate! {
                latestDate = parsedDate.date
                latestDateKey = parsedDate.dateKey
            }
        }

        let latestYM = latestDateKey.flatMap { DateHelper.yearMonth(from: $0) }
        return ImportPreviewResult(
            validItems: validItems,
            duplicateCount: duplicateCount,
            errors: errors,
            latestImportedYearMonth: latestYM
        )
    }

    private static func mapType(_ raw: String) -> TransactionType? {
        switch raw {
        case "支出": return .expense
        case "收入": return .income
        case "报销": return .reimbursement
        case "报销记录": return .reimbursementRecord
        default: return nil
        }
    }
}
