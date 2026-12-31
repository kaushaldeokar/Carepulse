package com.carepulse.analytics;

import com.carepulse.common.NotFoundException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AnalyticsService {

    private final JdbcTemplate jdbc;

    public AnalyticsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public CampaignConversionView campaign(UUID campaignId) {
        Map<String, Object> campaign = jdbc.queryForList(
                "SELECT name, status FROM campaign WHERE id = ?", campaignId).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Unknown campaign: " + campaignId));

        Map<String, Long> journeysByState = counts(
                "SELECT state, count(*) FROM journey_instance WHERE campaign_id = ? GROUP BY state", campaignId);
        Map<String, Long> messagesByStatus = counts("""
                SELECT m.status, count(*) FROM message m
                JOIN journey_instance j ON j.id = m.journey_instance_id
                WHERE j.campaign_id = ? GROUP BY m.status""", campaignId);

        long total = journeysByState.values().stream().mapToLong(Long::longValue).sum();
        Long converted = jdbc.queryForObject("""
                SELECT count(DISTINCT j.id) FROM journey_instance j
                JOIN message m ON m.journey_instance_id = j.id
                WHERE j.campaign_id = ? AND m.status = 'ACTED'""", Long.class, campaignId);
        long acted = converted == null ? 0 : converted;

        return new CampaignConversionView(campaignId, (String) campaign.get("name"), (String) campaign.get("status"),
                journeysByState, messagesByStatus, total, acted, total == 0 ? 0.0 : (double) acted / total);
    }

    /** Journeys with at least minTouches delivered messages and no patient action since the first touch. */
    public List<DropOffView> dropOffs(int minTouches) {
        return jdbc.query("""
                SELECT * FROM (
                    SELECT p.id AS patient_id, p.patient_ref, j.campaign_id, count(m.id) AS touches,
                           min(m.created_at) AS first_touch, max(m.created_at) AS last_touch
                    FROM message m
                    JOIN journey_instance j ON j.id = m.journey_instance_id
                    JOIN patient p ON p.id = j.patient_id
                    WHERE m.status IN ('SENT', 'DELIVERED', 'READ')
                    GROUP BY p.id, p.patient_ref, j.id, j.campaign_id
                ) t
                WHERE t.touches >= ?
                  AND NOT EXISTS (SELECT 1 FROM patient_action a
                                  WHERE a.patient_id = t.patient_id AND a.occurred_at >= t.first_touch)
                ORDER BY t.touches DESC, t.last_touch DESC""",
                (rs, i) -> new DropOffView(rs.getString("patient_ref"), rs.getObject("campaign_id", UUID.class),
                        rs.getLong("touches"), toInstant(rs.getTimestamp("first_touch")),
                        toInstant(rs.getTimestamp("last_touch"))),
                minTouches);
    }

    private Map<String, Long> counts(String sql, Object... args) {
        Map<String, Long> result = new TreeMap<>();
        jdbc.query(sql, rs -> {
            result.put(rs.getString(1), rs.getLong(2));
        }, args);
        return result;
    }

    private static java.time.Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
