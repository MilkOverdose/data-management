package com.example.backend.service;

import com.example.backend.model.DataRecord;
import com.example.backend.model.FieldType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class RecordQueryService {

    @PersistenceContext
    private EntityManager em;

    public record Page(long total, List<DataRecord> records) {}

    /**
     * searchPath and sortPath are JSON paths such as $."Breed", or null.
     * They are passed to MySQL as parameters, never pasted into the SQL.
     */
    @Transactional(readOnly = true)
    public Page find(Long datasetId, String term, String searchPath,
                     String sortPath, FieldType sortType, boolean desc,
                     int page, int size) {

        boolean hasTerm = term != null && !term.isEmpty();
        StringBuilder where = new StringBuilder(" WHERE dataset_id = :did");
        if (hasTerm) {
            if (searchPath == null) {
                where.append(" AND LOWER(CAST(JSON_EXTRACT(data, '$.*') AS CHAR)) LIKE LOWER(:pattern)");
            } else {
                where.append(" AND LOWER(JSON_UNQUOTE(JSON_EXTRACT(data, :searchPath))) LIKE LOWER(:pattern)");
            }
        }

        String order = " ORDER BY id";
        if (sortPath != null) {
            String raw = "NULLIF(JSON_UNQUOTE(JSON_EXTRACT(data, :sortPath)), 'null')";
            String expr = sortType == FieldType.NUMBER
                    ? "CAST(" + raw + " AS DECIMAL(30,10))"
                    : "LOWER(" + raw + ")";
            order = " ORDER BY (" + expr + ") IS NULL, " + expr + (desc ? " DESC" : " ASC") + ", id";
        }

        Query count = em.createNativeQuery("SELECT COUNT(*) FROM data_record" + where);
        Query rows = em.createNativeQuery("SELECT * FROM data_record" + where + order, DataRecord.class);

        for (Query q : new Query[]{count, rows}) {
            q.setParameter("did", datasetId);
            if (hasTerm) {
                q.setParameter("pattern", likePattern(term));
                if (searchPath != null) {
                    q.setParameter("searchPath", searchPath);
                }
            }
        }
        if (sortPath != null) {
            rows.setParameter("sortPath", sortPath);
        }
        rows.setFirstResult(page * size);
        rows.setMaxResults(size);

        long total = ((Number) count.getSingleResult()).longValue();
        @SuppressWarnings("unchecked")
        List<DataRecord> found = rows.getResultList();
        return new Page(total, found);
    }

    private static String likePattern(String term) {
        String escaped = term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}