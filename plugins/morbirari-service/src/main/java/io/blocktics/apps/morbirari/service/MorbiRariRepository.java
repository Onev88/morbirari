package io.blocktics.apps.morbirari.service;

import io.blocktics.apps.morbirari.service.MorbiRariJdbc;
import io.blocktics.apps.morbirari.service.MorbiRariProperties;
import io.blocktics.apps.morbirari.api.MorbiRariModels.ActivityItem;
import io.blocktics.apps.morbirari.api.MorbiRariModels.CatalogStats;
import io.blocktics.apps.morbirari.api.MorbiRariModels.ClassificationContext;
import io.blocktics.apps.morbirari.api.MorbiRariModels.DiseaseDetail;
import io.blocktics.apps.morbirari.api.MorbiRariModels.DrugItem;
import io.blocktics.apps.morbirari.api.MorbiRariModels.GeneItem;
import io.blocktics.apps.morbirari.api.MorbiRariModels.GeoGroup;
import io.blocktics.apps.morbirari.api.MorbiRariModels.GeoPrevalence;
import io.blocktics.apps.morbirari.api.MorbiRariModels.HomeRecentDrug;
import io.blocktics.apps.morbirari.api.MorbiRariModels.HomeRecentTrial;
import io.blocktics.apps.morbirari.api.MorbiRariModels.HomeRecentUpdates;
import io.blocktics.apps.morbirari.api.MorbiRariModels.IngestRunItem;
import io.blocktics.apps.morbirari.api.MorbiRariModels.KeyFacts;
import io.blocktics.apps.morbirari.api.MorbiRariModels.OrganizationItem;
import io.blocktics.apps.morbirari.api.MorbiRariModels.OtherLanguageLabel;
import io.blocktics.apps.morbirari.api.MorbiRariModels.PhenotypeItem;
import io.blocktics.apps.morbirari.api.MorbiRariModels.RelatedDisease;
import io.blocktics.apps.morbirari.api.MorbiRariModels.SearchHit;
import io.blocktics.apps.morbirari.api.MorbiRariModels.TrialItem;
import io.blocktics.apps.morbirari.api.MorbiRariModels.TrialLocationItem;
import io.blocktics.apps.morbirari.api.MorbiRariModels.XrefItem;
import io.blocktics.apps.morbirari.service.MorbiRariSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Repositorio SQL de solo lectura sobre la base de datos Morbi Rari gestionada por Alembic (Regla #8).
 */
@Repository
public class MorbiRariRepository implements io.blocktics.apps.morbirari.api.MorbiRariCatalogService {

    private static final Logger log = LoggerFactory.getLogger(MorbiRariRepository.class);
    private static final Pattern DMY_PATTERN = Pattern.compile("^(\\d{2})/(\\d{2})/(\\d{4})$");

    private final JdbcTemplate jdbc;
    private final MorbiRariProperties props;
    private final MorbiRariSanitizer sanitizer;

    public MorbiRariRepository(
            MorbiRariJdbc morbiRariJdbc,
            MorbiRariProperties props,
            MorbiRariSanitizer sanitizer
    ) {
        this.jdbc = morbiRariJdbc.template();
        this.props = props;
        this.sanitizer = sanitizer;
    }

    private String t(String table) {
        return props.safeSchemaPrefix() + table;
    }

    /** BÃºsqueda de respaldo sobre PostgreSQL con {@code pg_trgm} + {@code mr_unaccent} (Regla #1). */
    public List<SearchHit> searchFallback(String query, String lang, int limit) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        int safeLimit = Math.max(1, Math.min(limit, 50));
        String sql = """
                SELECT slug, orpha_code, label FROM (
                    SELECT DISTINCT ON (d.id) d.slug, d.orpha_code, dl.label,
                           similarity(%smr_unaccent(lower(dl.label)), %smr_unaccent(lower(?))) AS sim
                    FROM %s dl
                    JOIN %s d ON d.id = dl.disease_id
                    WHERE d.status = 'active'
                      AND dl.lang IN (?, 'en')
                      AND (%smr_unaccent(lower(dl.label)) %% %smr_unaccent(lower(?)) OR d.orpha_code = ?)
                    ORDER BY d.id, sim DESC
                ) ranked
                ORDER BY ranked.sim DESC, ranked.label ASC
                LIMIT ?
                """.formatted(
                props.safeSchemaPrefix(), props.safeSchemaPrefix(),
                t("disease_label"), t("disease"),
                props.safeSchemaPrefix(), props.safeSchemaPrefix()
        );
        try {
            return jdbc.query(sql, (rs, i) -> new SearchHit(
                    rs.getString("slug"),
                    rs.getString("orpha_code"),
                    rs.getString("label"),
                    List.of(),
                    null
            ), query, lang, query, query.trim(), safeLimit);
        } catch (DataAccessException ex) {
            log.warn("Fallback pg_trgm fallÃ³: {}", ex.getMessage());
            return searchIlikeFallback(query, lang, safeLimit);
        }
    }

    private List<SearchHit> searchIlikeFallback(String query, String lang, int limit) {
        String pattern = "%" + query.trim() + "%";
        String sql = """
                SELECT DISTINCT ON (d.id) d.slug, d.orpha_code, dl.label
                FROM %s dl
                JOIN %s d ON d.id = dl.disease_id
                WHERE d.status = 'active'
                  AND dl.lang IN (?, 'en')
                  AND (dl.label ILIKE ? OR d.orpha_code = ?)
                ORDER BY d.id, dl.label ASC
                LIMIT ?
                """.formatted(t("disease_label"), t("disease"));
        try {
            return jdbc.query(sql, (rs, i) -> new SearchHit(
                    rs.getString("slug"),
                    rs.getString("orpha_code"),
                    rs.getString("label"),
                    List.of(),
                    null
            ), lang, pattern, query.trim(), limit);
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    /** Filtro booleano por fenotipos HPO â€” orden alfabÃ©tico determinista, sin puntuaciÃ³n (Regla #16 / ADR-0002). */
    public List<SearchHit> filterByPhenotypes(List<String> hpoIds, String lang, int limit) {
        if (hpoIds == null || hpoIds.isEmpty()) {
            return List.of();
        }
        List<String> clean = hpoIds.stream()
                .map(String::trim)
                .filter(s -> s.matches("^HP:\\d{7}$"))
                .distinct()
                .toList();
        if (clean.isEmpty()) {
            return List.of();
        }
        int safeLimit = Math.max(1, Math.min(limit, 50));
        String placeholders = String.join(",", clean.stream().map(s -> "?").toList());
        String sql = """
                SELECT d.slug, d.orpha_code,
                       COALESCE(
                           MAX(CASE WHEN dl.lang = ? AND dl.label_type = 'preferred' THEN dl.label END),
                           MAX(CASE WHEN dl.lang = 'en' AND dl.label_type = 'preferred' THEN dl.label END),
                           'ORPHA ' || d.orpha_code
                       ) AS preferred_label
                FROM %s d
                JOIN %s dp ON dp.disease_id = d.id
                LEFT JOIN %s dl ON dl.disease_id = d.id AND dl.lang IN (?, 'en')
                WHERE d.status = 'active'
                  AND dp.hpo_id IN (%s)
                GROUP BY d.id, d.slug, d.orpha_code
                HAVING COUNT(DISTINCT dp.hpo_id) = ?
                ORDER BY preferred_label ASC
                LIMIT ?
                """.formatted(t("disease"), t("disease_phenotype"), t("disease_label"), placeholders);

        List<Object> params = new ArrayList<>();
        params.add(lang);
        params.add(lang);
        params.addAll(clean);
        params.add(clean.size());
        params.add(safeLimit);

        try {
            return jdbc.query(sql, (rs, i) -> new SearchHit(
                    rs.getString("slug"),
                    rs.getString("orpha_code"),
                    rs.getString("preferred_label"),
                    List.of(),
                    null
            ), params.toArray());
        } catch (DataAccessException ex) {
            log.warn("Filtro booleano HPO fallÃ³: {}", ex.getMessage());
            return List.of();
        }
    }

    public Optional<DiseaseDetail> findDiseaseBySlug(String slug, String lang) {
        String diseaseSql = "SELECT id, slug, orpha_code, disease_type, status, expert_link FROM " + t("disease") + " WHERE slug = ? LIMIT 1";
        List<DiseaseRow> diseases;
        try {
            diseases = jdbc.query(diseaseSql, (rs, i) -> new DiseaseRow(
                    rs.getObject("id", UUID.class),
                    rs.getString("slug"),
                    rs.getString("orpha_code"),
                    rs.getString("disease_type"),
                    rs.getString("status"),
                    rs.getString("expert_link")
            ), slug);
        } catch (DataAccessException ex) {
            log.warn("No se pudo consultar enfermedad '{}': {}", slug, ex.getMessage());
            return Optional.empty();
        }

        if (diseases.isEmpty()) {
            return Optional.empty();
        }
        DiseaseRow d = diseases.getFirst();

        // Labels (preferido + sinÃ³nimos)
        List<LabelRow> labels = jdbc.query(
                "SELECT lang, label, label_type FROM " + t("disease_label") + " WHERE disease_id = ? AND lang IN (?, 'en')",
                (rs, i) -> new LabelRow(rs.getString("lang"), rs.getString("label"), rs.getString("label_type")),
                d.id(), lang
        );
        List<LabelRow> langLabels = labels.stream().filter(l -> lang.equals(l.lang())).toList();
        List<LabelRow> chosenLabels = langLabels.isEmpty()
                ? labels.stream().filter(l -> "en".equals(l.lang())).toList()
                : langLabels;
        String preferredLabel = chosenLabels.stream()
                .filter(l -> "preferred".equals(l.labelType()))
                .map(LabelRow::label)
                .findFirst()
                .orElse("ORPHA " + d.orphaCode());
        String labelLang = chosenLabels.isEmpty() ? "en" : chosenLabels.getFirst().lang();
        List<String> synonyms = chosenLabels.stream()
                .filter(l -> "synonym".equals(l.labelType()))
                .map(LabelRow::label)
                .toList();

        // DefiniciÃ³n sanitizada con jsoup (Regla #18)
        List<ContentRow> contents = jdbc.query(
                "SELECT lang, body FROM " + t("disease_content") + " WHERE disease_id = ? AND block_type = 'definition' AND lang IN (?, 'en')",
                (rs, i) -> new ContentRow(rs.getString("lang"), rs.getString("body")),
                d.id(), lang
        );
        ContentRow chosenDef = contents.stream().filter(c -> lang.equals(c.lang())).findFirst()
                .or(() -> contents.stream().filter(c -> "en".equals(c.lang())).findFirst())
                .orElse(null);
        String sanitizedDefinition = chosenDef != null ? sanitizer.sanitizeDefinition(chosenDef.body()) : null;
        String definitionLang = chosenDef != null ? chosenDef.lang() : null;

        // Cross-references (OMIM solo enlace â€” Regla #13)
        List<XrefItem> xrefs = jdbc.query(
                "SELECT source_ns, source_id, relation, validated FROM " + t("disease_xref") + " WHERE disease_id = ? ORDER BY source_ns, source_id",
                (rs, i) -> {
                    String ns = rs.getString("source_ns");
                    String sid = rs.getString("source_id");
                    return new XrefItem(ns, sid, rs.getString("relation"), rs.getBoolean("validated"), buildExternalUrl(ns, sid));
                },
                d.id()
        );

        // Procedencia y frescura (Regla #5)
        List<ProvRow> provs = jdbc.query(
                "SELECT s.attribution_text, p.source_version, p.retrieved_at " +
                "FROM " + t("provenance") + " p " +
                "JOIN " + t("source") + " s ON s.id = p.source_id " +
                "JOIN " + t("disease_label") + " dl ON dl.provenance_id = p.id " +
                "WHERE dl.disease_id = ? ORDER BY p.retrieved_at DESC LIMIT 1",
                (rs, i) -> new ProvRow(
                        rs.getString("attribution_text"),
                        rs.getString("source_version"),
                        rs.getObject("retrieved_at", OffsetDateTime.class)
                ),
                d.id()
        );
        ProvRow prov = provs.isEmpty() ? null : provs.getFirst();

        KeyFacts keyFacts = loadKeyFacts(d.id(), lang);
        List<GeoGroup> geography = loadGeographicPrevalence(d.id(), lang);
        List<PhenotypeItem> phenotypes = loadPhenotypes(d.id(), lang);
        List<GeneItem> genes = loadGenes(d.id());
        List<GeneItem> subtypeGenes = genes.isEmpty() ? loadSubtypeGenes(d.orphaCode(), lang) : List.of();
        List<TrialItem> trials = loadTrials(d.id(), 25);
        List<DrugItem> drugs = loadDrugs(d.id(), 30);
        List<ActivityItem> recentActivity = buildRecentActivity(trials, drugs, 8);
        List<OrganizationItem> organizations = loadOrganizations(d.id());
        List<ClassificationContext> classifications = loadClassifications(d.orphaCode(), lang);
        List<OtherLanguageLabel> otherLanguages = loadOtherLanguages(d.id(), props.getSupportedLocales());
        String japanDesignation = loadJapanDesignation(d.id());

        return Optional.of(new DiseaseDetail(
                d.id(), d.slug(), d.orphaCode(), d.diseaseType(), d.status(), d.expertLink(),
                preferredLabel, labelLang, synonyms,
                sanitizedDefinition, definitionLang,
                keyFacts, geography, phenotypes, genes, subtypeGenes,
                trials, drugs, recentActivity, organizations, classifications,
                otherLanguages, japanDesignation, xrefs,
                prov != null ? prov.attribution() : null,
                prov != null ? prov.sourceVersion() : null,
                prov != null ? prov.retrievedAt() : null
        ));
    }

    private KeyFacts loadKeyFacts(UUID diseaseId, String lang) {
        Set<String> inheritance = new LinkedHashSet<>();
        Set<String> onset = new LinkedHashSet<>();
        try {
            List<AttrRow> attrs = jdbc.query(
                    "SELECT attr_type, value, lang FROM " + t("disease_attribute") + " WHERE disease_id = ? AND lang IN (?, 'en')",
                    (rs, i) -> new AttrRow(rs.getString("attr_type"), rs.getString("value"), rs.getString("lang")),
                    diseaseId, lang
            );
            pickAttr(attrs, "inheritance", lang, inheritance);
            pickAttr(attrs, "age_of_onset", lang, onset);
        } catch (DataAccessException ignored) {}

        String prevClass = null;
        String prevType = null;
        String prevArea = null;
        try {
            List<PrevRow> prev = jdbc.query(
                    "SELECT prevalence_class, prevalence_type, geographic_area FROM " + t("epidemiology") +
                    " WHERE disease_id = ? AND lang IN (?, 'en') AND prevalence_class IS NOT NULL " +
                    " AND prevalence_class NOT IN ('Desconocido', 'Unknown') " +
                    " ORDER BY CASE WHEN geographic_area IN ('Mundial', 'Worldwide') THEN 0 WHEN geographic_area IN ('Europa', 'Europe') THEN 1 ELSE 2 END, " +
                    " (validation_status = 'Validated') DESC " +
                    " LIMIT 1",
                    (rs, i) -> new PrevRow(rs.getString("prevalence_class"), rs.getString("prevalence_type"), rs.getString("geographic_area")),
                    diseaseId, lang
            );
            if (!prev.isEmpty()) {
                prevClass = prev.getFirst().prevalenceClass();
                prevType = prev.getFirst().prevalenceType();
                prevArea = prev.getFirst().area();
            }
        } catch (DataAccessException ignored) {}

        return new KeyFacts(List.copyOf(inheritance), List.copyOf(onset), prevClass, prevType, prevArea);
    }

    private List<GeoGroup> loadGeographicPrevalence(UUID diseaseId, String lang) {
        try {
            List<GeoRaw> rows = jdbc.query(
                    "SELECT geographic_area, prevalence_type, prevalence_class, val_moy, validation_status " +
                    "FROM " + t("epidemiology") + " " +
                    "WHERE disease_id = ? AND lang = ? " +
                    "  AND geographic_area IS NOT NULL " +
                    "  AND geographic_area NOT IN ('Mundial', 'Worldwide', 'Europa', 'Europe') " +
                    "  AND val_moy IS NOT NULL AND val_moy <> '0.0' AND prevalence_type IS NOT NULL " +
                    "ORDER BY prevalence_type, (val_moy)::float DESC",
                    (rs, i) -> new GeoRaw(
                            rs.getString("geographic_area"),
                            rs.getString("prevalence_type"),
                            rs.getString("prevalence_class"),
                            parseDoubleSafe(rs.getString("val_moy")),
                            "Validated".equalsIgnoreCase(rs.getString("validation_status"))
                    ),
                    diseaseId, lang
            );
            Map<String, List<GeoRaw>> grouped = new LinkedHashMap<>();
            for (GeoRaw r : rows) {
                if (r.value() > 0) {
                    grouped.computeIfAbsent(r.type(), k -> new ArrayList<>()).add(r);
                }
            }
            return grouped.entrySet().stream()
                    .map(entry -> {
                        double max = entry.getValue().stream().mapToDouble(GeoRaw::value).max().orElse(1.0);
                        List<GeoPrevalence> items = entry.getValue().stream()
                                .map(r -> new GeoPrevalence(
                                        r.area(), r.prevalenceClass(), r.value(), r.validated(),
                                        (int) Math.max(4, Math.min(100, Math.round((r.value() / max) * 100.0)))
                                ))
                                .toList();
                        return new GeoGroup(entry.getKey(), max, items);
                    })
                    .sorted(Comparator.comparingInt((GeoGroup g) -> g.rows().size()).reversed())
                    .toList();
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    private List<PhenotypeItem> loadPhenotypes(UUID diseaseId, String lang) {
        try {
            return jdbc.query(
                    "SELECT p.hpo_id, p.label_en, pl.label AS translated, dp.frequency_rank, dp.frequency_id " +
                    "FROM " + t("disease_phenotype") + " dp " +
                    "JOIN " + t("phenotype") + " p ON p.hpo_id = dp.hpo_id " +
                    "LEFT JOIN " + t("phenotype_label") + " pl ON pl.hpo_id = p.hpo_id AND pl.lang = ? " +
                    "WHERE dp.disease_id = ? " +
                    "ORDER BY dp.frequency_rank NULLS LAST, COALESCE(pl.label, p.label_en)",
                    (rs, i) -> {
                        String translated = rs.getString("translated");
                        int rankObj = rs.getInt("frequency_rank");
                        Integer rank = rs.wasNull() ? null : rankObj;
                        return new PhenotypeItem(
                                rs.getString("hpo_id"),
                                translated != null ? translated : rs.getString("label_en"),
                                translated != null,
                                rank,
                                rs.getString("frequency_id")
                        );
                    },
                    lang, diseaseId
            );
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    private List<GeneItem> loadGenes(UUID diseaseId) {
        try {
            return jdbc.query(
                    "SELECT g.symbol, g.name, dg.association_type, dg.association_status, " +
                    "       g.hgnc_id, g.ensembl_id, g.uniprot_id, g.omim_id, dg.source_pmids::text AS source_pmids_text " +
                    "FROM " + t("disease_gene") + " dg " +
                    "JOIN " + t("gene") + " g ON g.id = dg.gene_id " +
                    "WHERE dg.disease_id = ? " +
                    "ORDER BY CASE WHEN dg.association_type ILIKE '%disease-causing%' THEN 0 ELSE 1 END, g.symbol",
                    (rs, i) -> new GeneItem(
                            rs.getString("symbol"),
                            rs.getString("name"),
                            rs.getString("association_type"),
                            rs.getString("association_status"),
                            rs.getString("hgnc_id"),
                            rs.getString("ensembl_id"),
                            rs.getString("uniprot_id"),
                            rs.getString("omim_id"),
                            parseStringList(rs.getString("source_pmids_text")),
                            null,
                            null
                    ),
                    diseaseId
            );
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    private List<GeneItem> loadSubtypeGenes(String orphaCode, String lang) {
        try {
            return jdbc.query(
                    "SELECT DISTINCT ON (g.symbol, child.slug) " +
                    "       g.symbol, g.name, dg.association_type, dg.association_status, " +
                    "       g.hgnc_id, g.ensembl_id, g.uniprot_id, g.omim_id, dg.source_pmids::text AS source_pmids_text, " +
                    "       child.slug, COALESCE(dl_lang.label, dl_en.label, 'ORPHA ' || child.orpha_code) AS label " +
                    "FROM " + t("classification_edge") + " e " +
                    "JOIN " + t("disease") + " child ON child.orpha_code = e.child_orpha AND child.status = 'active' " +
                    "JOIN " + t("disease_gene") + " dg ON dg.disease_id = child.id " +
                    "JOIN " + t("gene") + " g ON g.id = dg.gene_id " +
                    "LEFT JOIN " + t("disease_label") + " dl_lang ON dl_lang.disease_id = child.id AND dl_lang.lang = ? AND dl_lang.label_type = 'preferred' " +
                    "LEFT JOIN " + t("disease_label") + " dl_en ON dl_en.disease_id = child.id AND dl_en.lang = 'en' AND dl_en.label_type = 'preferred' " +
                    "WHERE e.parent_orpha = ? AND dg.association_type ILIKE '%disease-causing%' " +
                    "ORDER BY g.symbol, child.slug LIMIT 30",
                    (rs, i) -> new GeneItem(
                            rs.getString("symbol"),
                            rs.getString("name"),
                            rs.getString("association_type"),
                            rs.getString("association_status"),
                            rs.getString("hgnc_id"),
                            rs.getString("ensembl_id"),
                            rs.getString("uniprot_id"),
                            rs.getString("omim_id"),
                            parseStringList(rs.getString("source_pmids_text")),
                            rs.getString("slug"),
                            rs.getString("label")
                    ),
                    lang, orphaCode
            );
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    private List<TrialItem> loadTrials(UUID diseaseId, int limit) {
        try {
            List<TrialRaw> rows = jdbc.query(
                    "SELECT t.nct_id, t.title, t.status, t.phase, t.lead_sponsor, t.sponsor_class, t.start_date, t.last_update " +
                    "FROM " + t("disease_trial") + " dt " +
                    "JOIN " + t("trial") + " t ON t.nct_id = dt.nct_id " +
                    "WHERE dt.disease_id = ? " +
                    "ORDER BY CASE t.status WHEN 'RECRUITING' THEN 0 WHEN 'NOT_YET_RECRUITING' THEN 1 ELSE 2 END, " +
                    "         t.last_update DESC NULLS LAST LIMIT ?",
                    (rs, i) -> new TrialRaw(
                            rs.getString("nct_id"),
                            rs.getString("title"),
                            rs.getString("status"),
                            rs.getString("phase"),
                            rs.getString("lead_sponsor"),
                            rs.getString("sponsor_class"),
                            rs.getString("start_date"),
                            rs.getString("last_update")
                    ),
                    diseaseId, limit
            );
            if (rows.isEmpty()) return List.of();

            String placeholders = String.join(",", rows.stream().map(r -> "?").toList());
            Object[] ids = rows.stream().map(TrialRaw::nctId).toArray();
            Map<String, List<TrialLocationItem>> locsByTrial = new HashMap<>();
            jdbc.query(
                    "SELECT nct_id, facility, city, country FROM " + t("trial_location") +
                    " WHERE nct_id IN (" + placeholders + ") ORDER BY country, city",
                    rs -> {
                        locsByTrial.computeIfAbsent(rs.getString("nct_id"), k -> new ArrayList<>())
                                .add(new TrialLocationItem(
                                        rs.getString("facility"),
                                        rs.getString("city"),
                                        rs.getString("country")
                                ));
                    },
                    ids
            );

            return rows.stream().map(r -> {
                List<TrialLocationItem> locs = locsByTrial.getOrDefault(r.nctId(), List.of());
                List<String> countries = locs.stream()
                        .map(TrialLocationItem::country)
                        .filter(c -> c != null && !c.isBlank())
                        .distinct()
                        .toList();
                return new TrialItem(
                        r.nctId(), r.title(), r.status(), r.phase(),
                        r.leadSponsor(), r.sponsorClass(), r.startDate(), r.lastUpdate(),
                        locs, countries
                );
            }).toList();
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    private List<DrugItem> loadDrugs(UUID diseaseId, int limit) {
        try {
            return jdbc.query(
                    "SELECT d.agency, d.medicine_name, d.active_substance, d.status, d.designation_date, d.url, dd.matched_on " +
                    "FROM " + t("disease_drug") + " dd " +
                    "JOIN " + t("orphan_drug") + " d ON d.id = dd.drug_id " +
                    "WHERE dd.disease_id = ? " +
                    "ORDER BY d.designation_date DESC NULLS LAST LIMIT ?",
                    (rs, i) -> new DrugItem(
                            rs.getString("agency"),
                            rs.getString("medicine_name"),
                            rs.getString("active_substance"),
                            rs.getString("status"),
                            rs.getString("designation_date"),
                            rs.getString("url"),
                            rs.getString("matched_on")
                    ),
                    diseaseId, limit
            );
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    /** Orden cronolÃ³gico descendente determinista sin ranking de relevancia (ADR-0005 / Regla #19). */
    private List<ActivityItem> buildRecentActivity(List<TrialItem> trials, List<DrugItem> drugs, int limit) {
        List<ActivityItem> items = new ArrayList<>();
        for (TrialItem tr : trials) {
            String date = normalizeSourceDate(tr.lastUpdate() != null ? tr.lastUpdate() : tr.startDate());
            if (date == null) continue;
            items.add(new ActivityItem(
                    "trial", date, tr.nctId(), tr.title(),
                    tr.status() + (tr.phase() != null ? " Â· " + tr.phase() : ""),
                    "https://clinicaltrials.gov/study/" + tr.nctId()
            ));
        }
        for (DrugItem dr : drugs) {
            String date = normalizeSourceDate(dr.designationDate());
            if (date == null) continue;
            String name = dr.medicineName() != null ? dr.medicineName() : (dr.activeSubstance() != null ? dr.activeSubstance() : "â€”");
            items.add(new ActivityItem(
                    "designation", date, dr.agency() + ":" + name, name,
                    dr.agency() + (dr.status() != null ? " Â· " + dr.status() : ""),
                    dr.url()
            ));
        }
        items.sort(Comparator.comparing(ActivityItem::date).reversed().thenComparing(ActivityItem::identifier));
        return items.size() > limit ? items.subList(0, limit) : items;
    }

    private List<OrganizationItem> loadOrganizations(UUID diseaseId) {
        try {
            return jdbc.query(
                    "SELECT o.name, o.website, o.country, o.patient_registry_url, o.expert_directory_url " +
                    "FROM " + t("disease_organization") + " dorg " +
                    "JOIN " + t("organization") + " o ON o.id = dorg.organization_id " +
                    "WHERE dorg.disease_id = ? AND o.status = 'active' ORDER BY o.name",
                    (rs, i) -> new OrganizationItem(
                            rs.getString("name"),
                            rs.getString("website"),
                            rs.getString("country"),
                            rs.getString("patient_registry_url"),
                            rs.getString("expert_directory_url")
                    ),
                    diseaseId
            );
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    private List<ClassificationContext> loadClassifications(String orphaCode, String lang) {
        try {
            String sql = """
                    WITH ctx AS (
                      SELECT c.name AS classification_name, 'parent' AS direction, e.parent_orpha AS other
                      FROM %s e
                      JOIN %s c ON c.id = e.classification_id
                      WHERE e.child_orpha = ? AND c.lang = ? AND e.parent_orpha IS NOT NULL
                      UNION ALL
                      SELECT c.name, 'child', e.child_orpha
                      FROM %s e
                      JOIN %s c ON c.id = e.classification_id
                      WHERE e.parent_orpha = ? AND c.lang = ?
                    )
                    SELECT ctx.classification_name, ctx.direction, d.slug, d.orpha_code,
                           COALESCE(dl_lang.label, dl_en.label, 'ORPHA ' || d.orpha_code) AS label
                    FROM ctx
                    JOIN %s d ON d.orpha_code = ctx.other AND d.status = 'active'
                    LEFT JOIN %s dl_lang ON dl_lang.disease_id = d.id AND dl_lang.lang = ? AND dl_lang.label_type = 'preferred'
                    LEFT JOIN %s dl_en ON dl_en.disease_id = d.id AND dl_en.lang = 'en' AND dl_en.label_type = 'preferred'
                    ORDER BY ctx.classification_name, ctx.direction, label
                    """.formatted(
                    t("classification_edge"), t("classification"),
                    t("classification_edge"), t("classification"),
                    t("disease"), t("disease_label"), t("disease_label")
            );
            Map<String, List<RelatedDisease>> parentsMap = new LinkedHashMap<>();
            Map<String, List<RelatedDisease>> childrenMap = new LinkedHashMap<>();
            jdbc.query(sql, rs -> {
                String name = rs.getString("classification_name");
                String dir = rs.getString("direction");
                RelatedDisease rel = new RelatedDisease(rs.getString("slug"), rs.getString("orpha_code"), rs.getString("label"));
                parentsMap.computeIfAbsent(name, k -> new ArrayList<>());
                childrenMap.computeIfAbsent(name, k -> new ArrayList<>());
                List<RelatedDisease> target = "parent".equals(dir) ? parentsMap.get(name) : childrenMap.get(name);
                if (target.stream().noneMatch(x -> x.slug().equals(rel.slug()))) {
                    target.add(rel);
                }
            }, orphaCode, lang, orphaCode, lang, lang);

            return parentsMap.keySet().stream()
                    .map(name -> new ClassificationContext(name, parentsMap.get(name), childrenMap.get(name)))
                    .toList();
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    private List<OtherLanguageLabel> loadOtherLanguages(UUID diseaseId, List<String> uiLangs) {
        try {
            String placeholders = String.join(",", uiLangs.stream().map(s -> "?").toList());
            List<Object> params = new ArrayList<>();
            params.add(diseaseId);
            params.addAll(uiLangs);
            Map<String, List<String>> byLang = new LinkedHashMap<>();
            jdbc.query(
                    "SELECT lang, label FROM " + t("disease_label") +
                    " WHERE disease_id = ? AND lang NOT IN (" + placeholders + ") ORDER BY lang, label_type",
                    (ResultSet rs) -> {
                        byLang.computeIfAbsent(rs.getString("lang"), k -> new ArrayList<>()).add(rs.getString("label"));
                    },
                    params.toArray()
            );
            return byLang.entrySet().stream()
                    .map(e -> new OtherLanguageLabel(e.getKey(), e.getValue()))
                    .toList();
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    private String loadJapanDesignation(UUID diseaseId) {
        try {
            List<String> rows = jdbc.queryForList(
                    "SELECT value FROM " + t("disease_attribute") + " WHERE disease_id = ? AND attr_type = 'jp_designation' LIMIT 1",
                    String.class, diseaseId
            );
            return rows.isEmpty() ? null : rows.getFirst();
        } catch (DataAccessException ex) {
            return null;
        }
    }

    public HomeRecentUpdates getHomeRecentUpdates(String lang, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 10));
        List<HomeRecentTrial> trials = List.of();
        List<HomeRecentDrug> drugs = List.of();
        try {
            trials = jdbc.query(
                    "SELECT d.slug, d.orpha_code, COALESCE(dl_lang.label, dl_en.label, 'ORPHA ' || d.orpha_code) AS dlabel, " +
                    "       t.nct_id, t.title, t.status, t.last_update " +
                    "FROM " + t("disease_trial") + " dt " +
                    "JOIN " + t("trial") + " t ON t.nct_id = dt.nct_id " +
                    "JOIN " + t("disease") + " d ON d.id = dt.disease_id " +
                    "LEFT JOIN " + t("disease_label") + " dl_lang ON dl_lang.disease_id = d.id AND dl_lang.label_type = 'preferred' AND dl_lang.lang = ? " +
                    "LEFT JOIN " + t("disease_label") + " dl_en ON dl_en.disease_id = d.id AND dl_en.label_type = 'preferred' AND dl_en.lang = 'en' " +
                    "WHERE d.status = 'active' ORDER BY t.last_update DESC NULLS LAST, t.nct_id LIMIT ?",
                    (rs, i) -> new HomeRecentTrial(
                            rs.getString("slug"), rs.getString("orpha_code"), rs.getString("dlabel"),
                            rs.getString("nct_id"), rs.getString("title"), rs.getString("status"), rs.getString("last_update")
                    ),
                    lang, safeLimit
            );
        } catch (DataAccessException ignored) {}

        try {
            drugs = jdbc.query(
                    "SELECT d.slug, d.orpha_code, COALESCE(dl_lang.label, dl_en.label, 'ORPHA ' || d.orpha_code) AS dlabel, " +
                    "       od.medicine_name, od.active_substance, od.designation_date, od.agency " +
                    "FROM " + t("disease_drug") + " dd " +
                    "JOIN " + t("orphan_drug") + " od ON od.id = dd.drug_id " +
                    "JOIN " + t("disease") + " d ON d.id = dd.disease_id " +
                    "LEFT JOIN " + t("disease_label") + " dl_lang ON dl_lang.disease_id = d.id AND dl_lang.label_type = 'preferred' AND dl_lang.lang = ? " +
                    "LEFT JOIN " + t("disease_label") + " dl_en ON dl_en.disease_id = d.id AND dl_en.label_type = 'preferred' AND dl_en.lang = 'en' " +
                    "WHERE d.status = 'active' ORDER BY od.id DESC LIMIT ?",
                    (rs, i) -> new HomeRecentDrug(
                            rs.getString("slug"), rs.getString("orpha_code"), rs.getString("dlabel"),
                            rs.getString("medicine_name"), rs.getString("active_substance"),
                            rs.getString("designation_date"), rs.getString("agency")
                    ),
                    lang, safeLimit
            );
        } catch (DataAccessException ignored) {}

        return new HomeRecentUpdates(trials, drugs);
    }

    private void pickAttr(List<AttrRow> all, String type, String lang, Set<String> out) {
        List<AttrRow> inLang = all.stream().filter(a -> type.equals(a.type()) && lang.equals(a.lang())).toList();
        List<AttrRow> chosen = inLang.isEmpty()
                ? all.stream().filter(a -> type.equals(a.type()) && "en".equals(a.lang())).toList()
                : inLang;
        chosen.forEach(a -> out.add(a.value()));
    }

    public List<OrganizationItem> searchOrganizations(String query, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 60));
        try {
            if (query != null && !query.isBlank()) {
                String pattern = "%" + query.trim() + "%";
                return jdbc.query(
                        "SELECT name, website, country, patient_registry_url, expert_directory_url " +
                        "FROM " + t("organization") + " WHERE status = 'active' AND (name ILIKE ? OR country ILIKE ?) " +
                        "ORDER BY name ASC LIMIT ?",
                        (rs, i) -> new OrganizationItem(
                                rs.getString("name"),
                                rs.getString("website"),
                                rs.getString("country"),
                                rs.getString("patient_registry_url"),
                                rs.getString("expert_directory_url")
                        ),
                        pattern, pattern, safeLimit
                );
            }
            return jdbc.query(
                    "SELECT name, website, country, patient_registry_url, expert_directory_url " +
                    "FROM " + t("organization") + " WHERE status = 'active' ORDER BY name ASC LIMIT ?",
                    (rs, i) -> new OrganizationItem(
                            rs.getString("name"),
                            rs.getString("website"),
                            rs.getString("country"),
                            rs.getString("patient_registry_url"),
                            rs.getString("expert_directory_url")
                    ),
                    safeLimit
            );
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    public long countOrganizations() {
        try {
            Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + t("organization") + " WHERE status = 'active'", Long.class);
            return count != null ? count : 0L;
        } catch (DataAccessException ex) {
            return 0L;
        }
    }

    public List<String> listActiveSlugs(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 5000));
        try {
            return jdbc.queryForList(
                    "SELECT slug FROM " + t("disease") + " WHERE status = 'active' ORDER BY slug ASC LIMIT ?",
                    String.class, safeLimit);
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    public List<IngestRunItem> listIngestRuns(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        String sql = """
                SELECT ir.id, s.name AS source_name, s.license_spdx, ir.started_at, ir.finished_at,
                       ir.status, ir.artifact_sha256, ir.source_version, ir.record_counts::text AS record_counts, ir.error
                FROM %s ir
                JOIN %s s ON s.id = ir.source_id
                ORDER BY ir.started_at DESC
                LIMIT ?
                """.formatted(t("ingest_run"), t("source"));
        try {
            return jdbc.query(sql, this::mapIngestRun, safeLimit);
        } catch (DataAccessException ex) {
            return List.of();
        }
    }

    public CatalogStats getCatalogStats() {
        try {
            Long active = jdbc.queryForObject("SELECT COUNT(*) FROM " + t("disease") + " WHERE status = 'active'", Long.class);
            Long retired = jdbc.queryForObject("SELECT COUNT(*) FROM " + t("disease") + " WHERE status <> 'active'", Long.class);
            Long sources = jdbc.queryForObject("SELECT COUNT(*) FROM " + t("source"), Long.class);
            Long runs = jdbc.queryForObject("SELECT COUNT(*) FROM " + t("ingest_run"), Long.class);
            Long failed = jdbc.queryForObject("SELECT COUNT(*) FROM " + t("ingest_run") + " WHERE status IN ('failed', 'aborted')", Long.class);
            return new CatalogStats(
                    active != null ? active : 0L,
                    retired != null ? retired : 0L,
                    sources != null ? sources : 0L,
                    runs != null ? runs : 0L,
                    failed != null ? failed : 0L
            );
        } catch (DataAccessException ex) {
            return new CatalogStats(0, 0, 0, 0, 0);
        }
    }

    private IngestRunItem mapIngestRun(ResultSet rs, int rowNum) throws SQLException {
        return new IngestRunItem(
                rs.getInt("id"),
                rs.getString("source_name"),
                rs.getString("license_spdx"),
                rs.getObject("started_at", OffsetDateTime.class),
                rs.getObject("finished_at", OffsetDateTime.class),
                rs.getString("status"),
                rs.getString("artifact_sha256"),
                rs.getString("source_version"),
                rs.getString("record_counts"),
                rs.getString("error")
        );
    }

    private static List<String> parseStringList(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        String trimmed = raw.trim();
        if ((trimmed.startsWith("[") && trimmed.endsWith("]"))
                || (trimmed.startsWith("{") && trimmed.endsWith("}"))) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        }
        if (trimmed.isEmpty()) return List.of();
        return Arrays.stream(trimmed.split(","))
                .map(s -> s.trim().replaceAll("^\"|\"$", ""))
                .filter(s -> !s.isBlank() && !"NULL".equalsIgnoreCase(s))
                .toList();
    }

    private static double parseDoubleSafe(String raw) {
        if (raw == null) return 0.0;
        try { return Double.parseDouble(raw); } catch (NumberFormatException e) { return 0.0; }
    }

    private static String normalizeSourceDate(String raw) {
        if (raw == null || raw.isBlank()) return null;
        if (raw.matches("^\\d{4}(-\\d{2}){0,2}$")) return raw;
        Matcher m = DMY_PATTERN.matcher(raw.trim());
        if (m.matches()) return m.group(3) + "-" + m.group(2) + "-" + m.group(1);
        return null;
    }

    private static String buildExternalUrl(String ns, String id) {
        if (ns == null || id == null) return null;
        return switch (ns.toUpperCase()) {
            case "OMIM" -> "https://omim.org/entry/" + id;
            case "MONDO" -> "https://monarchinitiative.org/MONDO:" + id.replace("MONDO:", "");
            case "ICD-10", "ICD10" -> "https://icd.who.int/browse10/2019/en#/" + id;
            case "MESH" -> "https://meshb.nlm.nih.gov/record/ui?ui=" + id;
            default -> null;
        };
    }

    private record DiseaseRow(UUID id, String slug, String orphaCode, String diseaseType, String status, String expertLink) {}
    private record LabelRow(String lang, String label, String labelType) {}
    private record ContentRow(String lang, String body) {}
    private record ProvRow(String attribution, String sourceVersion, OffsetDateTime retrievedAt) {}
    private record AttrRow(String type, String value, String lang) {}
    private record PrevRow(String prevalenceClass, String prevalenceType, String area) {}
    private record GeoRaw(String area, String type, String prevalenceClass, double value, boolean validated) {}
    private record TrialRaw(String nctId, String title, String status, String phase, String leadSponsor, String sponsorClass, String startDate, String lastUpdate) {}
}

