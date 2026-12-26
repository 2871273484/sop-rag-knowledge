package com.soprag.rag;

import java.util.List;

/**
 * 演示 FAQ。问题按车间口语写，答案按 SOP 原文参数写。
 */
public final class FaqSeedCatalog {

    private FaqSeedCatalog() {
    }

    public static List<FaqSeed> seeds() {
        return List.of(
                seed("FAQ-RC-001", "如何建立程式",
                        "按 SOP-RC-001 执行：先核对工单上的产品型号、封装形式、机台编号和计划程式名称。程式名称命名规则为工序代码-机台编号-产品族-版本，例如键合 WB-WB08-QFN48-V3。新建时选择“新建”，不得覆盖正在生产的程式。建立完成后状态为待审核，未审核程式不得下载到生产模式。"),
                seed("FAQ-RC-002", "参数怎么设置",
                        "参数设置以对应工序 SOP 的参数表为唯一依据。先设置安全相关参数，再设置工艺参数。温度、压力、时间、功率必须带单位录入。参数值按原文录入，例如键合工序焊接温度标准值为 260±5℃，不得写成“大约 260℃”。每录入一组参数，由第二人按参数卡复核。"),
                seed("FAQ-RC-003", "参数设置注意事项",
                        "参数设置注意事项用于防止错机台、错单位、错版本和未审核下载。禁止凭经验把温度上调或下调。注意区分标准值、上限值和下限值。机台编号、程式名称属于精确标识，复制粘贴后必须再目视核对一遍。发现参数卡、SOP 原文和机台当前值三者不一致时，立即停机并报告值班工程师。"),
                seed("FAQ-RC-004", "程式建立规则",
                        "程式建立按“核对工单—命名程式—录入参数—审核下载—首件放行”执行。程式名称必须完整填写，机台编号必须原样录入。复制程式只允许从同机台、同产品族的已批准程式复制。审核通过后由值班工程师执行下载，并完成 3 颗首件确认后才能量产。"),
                seed("FAQ-RC-005", "未审核程式能不能下载",
                        "不能。SOP-RC-001 规定建立完成后状态为待审核，未审核程式不得下载到生产模式。审核通过后由值班工程师执行下载，并完成 3 颗首件确认后才能量产。"),
                seed("FAQ-WB-001", "焊接温度设多少",
                        "焊接温度按 SOP-WB-003 原文执行。WB-08 机台焊接温度标准值为 260±5℃，实测必须落在 255℃ 至 265℃。WB-12 机台焊接温度标准值为 255±5℃，上限值为 260℃，不得套用 WB-08 的 260±5℃。禁止把焊接温度写成“大约 260℃”。"),
                seed("FAQ-WB-002", "WB-08焊接温度是多少",
                        "SOP-WB-003 规定 WB-08 机台焊接温度标准值为 260±5℃，允许范围 255～265℃，上限值不得高于 265℃。到温后保温 10～15 分钟。不得写成大约 260℃。"),
                seed("FAQ-WB-003", "WB-12焊接温度是多少",
                        "SOP-WB-003 规定 WB-12 机台焊接温度标准值为 255±5℃，上限值为 260℃，下限值为 250℃。WB-12 不得套用 WB-08 的 260±5℃。"),
                seed("FAQ-WB-004", "金线拉力标准是多少",
                        "SOP-WB-003 规定每班至少做一次拉力测试。金线拉力标准值为不低于 6 gf。"),
                seed("FAQ-DA-001", "DA-03用什么程式",
                        "SOP-DA-004 规定 DA-03 机台芯片贴装适用程式名称为 DA-DA03-QFN48-V4。下载前必须核对该程式名称，不得套用其他机台程式。"),
                seed("FAQ-DA-002", "银胶要回温多久",
                        "SOP-DA-004 规定银胶回温时间标准值为 60 分钟，允许范围 60～90 分钟，回温环境温度为 23±2℃。超时银胶禁止上机。"),
                seed("FAQ-DA-003", "贴片固化温度多少",
                        "SOP-DA-004 规定银胶固化温度标准值为 175±5℃，允许范围 170～180℃；固化时间标准值为 60±5 分钟，允许范围 55～65 分钟。"),
                seed("FAQ-DA-004", "贴片压力设多少",
                        "SOP-DA-004 规定 DA-03 贴片压力标准值为 1.2±0.2 N，允许范围 1.0～1.4 N。贴片位置公差为 ±50 μm，不得超过 ±50 μm。"),
                seed("FAQ-DC-001", "切割进给速度多少",
                        "SOP-DC-002 规定 DC-05 机台进给速度标准值为 40±5 mm/s，允许范围 35～45 mm/s。主轴转速标准值为 30000±500 rpm。"),
                seed("FAQ-DC-002", "切割崩边允许多宽",
                        "SOP-DC-002 规定 QFN48 切割崩边宽度标准值为 ≤15 μm，不得超过 15 μm。超标立即停机并报告值班工程师。"),
                seed("FAQ-DC-003", "切割后清洗多久",
                        "SOP-DC-002 规定切割完成后用去离子水清洗，清洗时间标准值为 90±10 秒，允许范围 80～100 秒。"),
                seed("FAQ-MK-001", "激光功率设多少",
                        "SOP-MK-001 规定 LM-02 机台激光功率标准值为 8.5±0.3 W，允许范围 8.2～8.8 W。打标速度标准值为 800±50 mm/s。程式名称固定为 MK-LM02-QFN48-V1。"),
                seed("FAQ-UF-001", "那个胶水怎么涂",
                        "车间说的“那个胶水”指底部填充胶，按 SOP-UF-002 执行。UF-02 机台预热台温度标准值为 90±5℃，针头高度标准值为 120±10 μm，涂覆速度标准值为 8±1 mm/s，单颗胶量标准值为 6.5±0.5 mg。溢胶宽度不得超过 0.20 mm。"),
                seed("FAQ-UF-002", "底部填充胶要回温多久",
                        "SOP-UF-002 规定从冷藏柜取出底部填充胶后，回温时间标准值为 90 分钟，回温完成前禁止开盖使用。"),
                seed("FAQ-UF-003", "底部填充胶固化温度多少",
                        "SOP-UF-002 规定底部填充胶固化温度标准值为 150±5℃，允许范围 145～155℃；固化时间标准值为 90±5 分钟，允许范围 85～95 分钟。"),
                seed("FAQ-ET-001", "PVD001腔体压力多少",
                        "SOP-ET-001 规定 PVD001 机台腔体压力标准值为 8.0±0.3 Pa，允许范围 7.7～8.3 Pa。程式名称必须为 ET-PVD001-QFN-V2。"),
                seed("FAQ-ET-002", "刻蚀时间设多少",
                        "SOP-ET-001 规定 PVD001 机台刻蚀时间标准值为 95±5 秒，允许范围 90～100 秒。射频功率标准值为 350±10 W。"),
                seed("FAQ-MD-001", "塑封模温多少",
                        "SOP-MD-005 规定 MD-07 机台上模温度标准值为 175±3℃，下模温度标准值为 175±3℃，允许范围均为 172～178℃。"),
                seed("FAQ-MD-002", "塑封后固化多久",
                        "SOP-MD-005 规定后固化温度标准值为 175±5℃，后固化时间标准值为 4±0.2 小时，允许范围 3.8～4.2 小时。"),
                seed("FAQ-JS-001", "减薄后厚度多少",
                        "SOP-JS-003 规定 QFN48 产品减薄后目标厚度标准值为 150±5 μm，允许范围 145～155 μm。每片至少测 5 点，片内厚度极差不超过 4 μm。"),
                seed("FAQ-FT-001", "当班良率下限多少",
                        "SOP-FT-006 规定 QFN48 当班良率下限为 98.5%，不得低于 98.5%。FT-09 测试程式名称为 FT-FT09-QFN48-V5。"),
                seed("FAQ-FT-002", "外观检验照度多少",
                        "SOP-FT-006 规定外观检验在 VI-01 检验台进行，照度标准值为 800～1200 lux，不得低于 800 lux。")
        );
    }

    private static FaqSeed seed(String code, String question, String answer) {
        return new FaqSeed(code, question, answer, documentCodeOf(code));
    }

    public static String documentCodeOf(String faqCode) {
        if (faqCode == null) {
            return null;
        }
        if (faqCode.startsWith("FAQ-RC-")) {
            return "SOP-RC-001";
        }
        if (faqCode.startsWith("FAQ-WB-")) {
            return "SOP-WB-003";
        }
        if (faqCode.startsWith("FAQ-DA-")) {
            return "SOP-DA-004";
        }
        if (faqCode.startsWith("FAQ-DC-")) {
            return "SOP-DC-002";
        }
        if (faqCode.startsWith("FAQ-MK-")) {
            return "SOP-MK-001";
        }
        if (faqCode.startsWith("FAQ-UF-")) {
            return "SOP-UF-002";
        }
        if (faqCode.startsWith("FAQ-ET-")) {
            return "SOP-ET-001";
        }
        if (faqCode.startsWith("FAQ-MD-")) {
            return "SOP-MD-005";
        }
        if (faqCode.startsWith("FAQ-JS-")) {
            return "SOP-JS-003";
        }
        if (faqCode.startsWith("FAQ-FT-")) {
            return "SOP-FT-006";
        }
        return null;
    }

    public record FaqSeed(String code, String question, String answer, String documentCode) {
    }
}
