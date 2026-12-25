package com.soprag.service.impl;

import com.soprag.config.RagProperties;
import com.soprag.embed.BgeM3Client;
import com.soprag.embed.DualEmbedding;
import com.soprag.embed.VectorLiterals;
import com.soprag.rag.FaqHit;
import com.soprag.service.FaqService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
public class FaqServiceImpl implements FaqService {

    private static final List<FaqSeed> SEEDS = List.of(
            new FaqSeed(
                    "FAQ-RC-001",
                    "如何建立程式",
                    "按 SOP-RC-001 执行：先核对工单上的产品型号、封装形式、机台编号和计划程式名称。程式名称命名规则为工序代码-机台编号-产品族-版本，例如键合 WB-WB08-QFN48-V3。新建时选择“新建”，不得覆盖正在生产的程式。建立完成后状态为待审核，未审核程式不得下载到生产模式。"
            ),
            new FaqSeed(
                    "FAQ-RC-002",
                    "参数怎么设置",
                    "参数怎么设置，以对应工序 SOP 的参数表为唯一依据。先设置安全相关参数，再设置工艺参数。温度、压力、时间、功率必须带单位录入。参数值按原文录入，例如键合工序焊接温度标准值为 260±5℃，不得写成“大约 260℃”。每录入一组参数，由第二人按参数卡复核。"
            ),
            new FaqSeed(
                    "FAQ-RC-003",
                    "参数设置注意事项",
                    "参数设置注意事项用于防止错机台、错单位、错版本和未审核下载。禁止凭经验把温度上调或下调。注意区分标准值、上限值和下限值。机台编号、程式名称属于精确标识，复制粘贴后必须再目视核对一遍。发现参数卡、SOP 原文和机台当前值三者不一致时，立即停机并报告值班工程师。"
            ),
            new FaqSeed(
                    "FAQ-RC-004",
                    "程式建立规则",
                    "程式建立按“核对工单—命名程式—录入参数—审核下载—首件放行”执行。程式名称必须完整填写，机台编号必须原样录入。复制程式只允许从同机台、同产品族的已批准程式复制。审核通过后由值班工程师执行下载，并完成 3 颗首件确认后才能量产。"
            ),
            new FaqSeed(
                    "FAQ-WB-001",
                    "焊接温度设多少",
                    "焊接温度按 SOP-WB-003 原文执行。WB-08 机台焊接温度标准值为 260±5℃，实测必须落在 255℃ 至 265℃。WB-12 机台焊接温度标准值为 255±5℃，上限值为 260℃，不得套用 WB-08 的 260±5℃。禁止把焊接温度写成“大约 260℃”。"
            )
    );

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Resource
    private BgeM3Client bgeM3Client;

    @Resource
    private RagProperties ragProperties;

    @Override
    public void ensureReady() {
        for (FaqSeed seed : SEEDS) {
            jdbcTemplate.update(
                    """
                            INSERT INTO faq (code, question, answer)
                            VALUES (?, ?, ?)
                            ON CONFLICT (code) DO NOTHING
                            """,
                    seed.code(),
                    seed.question(),
                    seed.answer()
            );
        }
        if (!bgeM3Client.available()) {
            return;
        }
        List<FaqRow> pending = jdbcTemplate.query(
                "SELECT id, question FROM faq WHERE \"isDelete\" = 0 AND embedding IS NULL",
                (rs, rowNum) -> new FaqRow(rs.getLong("id"), rs.getString("question"))
        );
        if (pending.isEmpty()) {
            return;
        }
        List<DualEmbedding> embeddings = bgeM3Client.embed(pending.stream().map(FaqRow::question).toList());
        for (int i = 0; i < pending.size(); i++) {
            jdbcTemplate.update(
                    "UPDATE faq SET embedding = CAST(? AS vector) WHERE id = ?",
                    VectorLiterals.toDenseLiteral(embeddings.get(i).getDense()),
                    pending.get(i).id()
            );
        }
        log.info("FAQ embeddings ready, count={}", pending.size());
    }

    @Override
    public FaqHit findBest(String question) {
        ensureReady();
        if (!bgeM3Client.available()) {
            return null;
        }
        DualEmbedding embedding = bgeM3Client.embed(List.of(question)).getFirst();
        String literal = VectorLiterals.toDenseLiteral(embedding.getDense());
        List<FaqHit> hits = jdbcTemplate.query(
                """
                        SELECT id, code, question, answer,
                               1 - (embedding <=> CAST(? AS vector)) AS score
                        FROM faq
                        WHERE "isDelete" = 0 AND embedding IS NOT NULL
                        ORDER BY embedding <=> CAST(? AS vector)
                        LIMIT 1
                        """,
                (rs, rowNum) -> {
                    FaqHit hit = new FaqHit();
                    hit.setId(rs.getLong("id"));
                    hit.setCode(rs.getString("code"));
                    hit.setQuestion(rs.getString("question"));
                    hit.setAnswer(rs.getString("answer"));
                    hit.setScore(rs.getDouble("score"));
                    return hit;
                },
                literal,
                literal
        );
        if (hits.isEmpty()) {
            return null;
        }
        FaqHit best = hits.getFirst();
        if (best.getScore() < ragProperties.getFaqThreshold()) {
            return null;
        }
        return best;
    }

    private record FaqSeed(String code, String question, String answer) {
    }

    private record FaqRow(long id, String question) {
    }
}
