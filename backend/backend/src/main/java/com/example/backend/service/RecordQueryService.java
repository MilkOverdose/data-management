package com.example.backend.service;

import com.example.backend.model.DataRecord;
import com.example.backend.model.FieldType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RecordQueryService {

    @PersistenceContext
    private EntityManager em;

    public record Page(long total, List<DataRecord> records) {}

    public enum Kind { CONTAINS, EQUALS, STARTS_WITH, EMPTY, NOT_EMPTY, NUMBER_RANGE, DATE_RANGE, BOOLEAN }

    /**
     * One filter. path is a JSON path such as $."Breed".
     * a and b hold the values: text for the text kinds, BigDecimal limits for NUMBER_RANGE,
     * ISO date strings for DATE_RANGE and a Boolean for BOOLEAN. A range limit may be null.
     */
    public record Filter(String path, Kind kind, Object a, Object b) {}

    /** The SQL pieces plus the named parameters each piece needs. */
    record Built(String where, String order,
                 Map<String, Object> whereParams, Map<String, Object> orderParams) {}

    /**
     * searchPath and sortPath are JSON paths such as $."Breed", or null.
     * Every value, including every path, is passed to MySQL as a parameter and never
     * pasted into the SQL text.
     */
    @Transactional(readOnly = true)
    public Page find(Long datasetId, String term, String searchPath, List<Filter> filters,
                     String sortPath, FieldType sortType, boolean desc,
                     int page, int size) {

        Built built = build(datasetId, term, searchPath, filters, sortPath, sortType, desc);

        Query count = em.createNativeQuery("SELECT COUNT(*) FROM data_record" + built.where());
        Query rows = em.createNativeQuery(
                "SELECT * FROM data_record" + built.where() + built.order(), DataRecord.class);

        for (Map.Entry<String, Object> e : built.whereParams().entrySet()) {
            count.setParameter(e.getKey(), e.getValue());
            rows.setParameter(e.getKey(), e.getValue());
        }
        for (Map.Entry<String, Object> e : built.orderParams().entrySet()) {
            rows.setParameter(e.getKey(), e.getValue());
        }
        rows.setFirstResult(page * size);
        rows.setMaxResults(size);

        long total = ((Number) count.getSingleResult()).longValue();
        @SuppressWarnings("unchecked")
        List<DataRecord> found = rows.getResultList();
        return new Page(total, found);
    }

    static Built build(Long datasetId, String term, String searchPath, List<Filter> filters,
                       String sortPath, FieldType sortType, boolean desc) {

        Map<String, Object> wp = new LinkedHashMap<>();
        StringBuilder where = new StringBuilder(" WHERE dataset_id = :did");
        wp.put("did", datasetId);

        if (term != null && !term.isEmpty()) {
            if (searchPath == null) {
                where.append(" AND LOWER(CAST(JSON_EXTRACT(data, '$.*') AS CHAR)) LIKE LOWER(:pattern)");
            } else {
                where.append(" AND LOWER(JSON_UNQUOTE(JSON_EXTRACT(data, :searchPath))) LIKE LOWER(:pattern)");
                wp.put("searchPath", searchPath);
            }
            wp.put("pattern", likePattern(term));
        }

        if (filters != null) {
            int i = 0;
            for (Filter f : filters) {
                addFilter(where, wp, f, i++);
            }
        }

        Map<String, Object> op = new LinkedHashMap<>();
        String order = " ORDER BY id";
        if (sortPath != null) {
            String raw = "NULLIF(JSON_UNQUOTE(JSON_EXTRACT(data, :sortPath)), 'null')";
            String expr = sortType == FieldType.NUMBER
                    ? "CAST(" + raw + " AS DECIMAL(30,10))"
                    : "LOWER(" + raw + ")";
            order = " ORDER BY (" + expr + ") IS NULL, " + expr + (desc ? " DESC" : " ASC") + ", id";
            op.put("sortPath", sortPath);
        }
        return new Built(where.toString(), order, wp, op);
    }

    private static void addFilter(StringBuilder where, Map<String, Object> wp, Filter f, int i) {
        String p = ":fp" + i;
        String a = ":fa" + i;
        String b = ":fb" + i;
        String raw = "JSON_EXTRACT(data, " + p + ")";
        String val = "NULLIF(JSON_UNQUOTE(" + raw + "), 'null')";
        wp.put("fp" + i, f.path());

        switch (f.kind()) {
            case CONTAINS -> {
                where.append(" AND LOWER(").append(val).append(") LIKE LOWER(").append(a).append(")");
                wp.put("fa" + i, likePattern((String) f.a()));
            }
            case STARTS_WITH -> {
                where.append(" AND LOWER(").append(val).append(") LIKE LOWER(").append(a).append(")");
                wp.put("fa" + i, startsPattern((String) f.a()));
            }
            case EQUALS -> {
                where.append(" AND LOWER(").append(val).append(") = LOWER(").append(a).append(")");
                wp.put("fa" + i, f.a());
            }
            case BOOLEAN -> {
                where.append(" AND LOWER(").append(val).append(") = ").append(a);
                wp.put("fa" + i, Boolean.TRUE.equals(f.a()) ? "true" : "false");
            }
            case EMPTY ->
                where.append(" AND (").append(val).append(" IS NULL OR TRIM(").append(val).append(") = '')");
            case NOT_EMPTY ->
                where.append(" AND (").append(val).append(" IS NOT NULL AND TRIM(").append(val).append(") <> '')");
            case NUMBER_RANGE -> {
                // only real JSON numbers take part, so text such as "abc" is never treated as 0
                where.append(" AND JSON_TYPE(").append(raw).append(") IN ('INTEGER', 'DOUBLE', 'DECIMAL')");
                if (f.a() != null) {
                    where.append(" AND CAST(").append(val).append(" AS DECIMAL(30,10)) >= ").append(a);
                    wp.put("fa" + i, f.a());
                }
                if (f.b() != null) {
                    where.append(" AND CAST(").append(val).append(" AS DECIMAL(30,10)) <= ").append(b);
                    wp.put("fb" + i, f.b());
                }
            }
            case DATE_RANGE -> {
                // dates are stored as yyyy-MM-dd; the first 10 characters are compared so that
                // values with a time after the date still match their day
                where.append(" AND ").append(val)
                        .append(" REGEXP '^[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]'");
                if (f.a() != null) {
                    where.append(" AND LEFT(").append(val).append(", 10) >= ").append(a);
                    wp.put("fa" + i, f.a());
                }
                if (f.b() != null) {
                    where.append(" AND LEFT(").append(val).append(", 10) <= ").append(b);
                    wp.put("fb" + i, f.b());
                }
            }
        }
    }

    private static String likePattern(String term) {
        return "%" + escapeLike(term) + "%";
    }

    private static String startsPattern(String term) {
        return escapeLike(term) + "%";
    }

    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
