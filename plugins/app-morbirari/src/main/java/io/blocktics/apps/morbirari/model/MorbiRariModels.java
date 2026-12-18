package io.blocktics.apps.morbirari.model;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class MorbiRariModels {

    private MorbiRariModels() {}

    public record SearchHit(
            String slug,
            String orphaCode,
            String preferredLabel,
            List<String> synonyms,
            String definition
    ) {}

    public record SearchResult(
            List<SearchHit> hits,
            boolean degraded,
            String engine
    ) {}

    public record XrefItem(
            String sourceNs,
            String sourceId,
            String relation,
            boolean validated,
            String externalUrl
    ) {}

    public record KeyFacts(
            List<String> inheritance,
            List<String> ageOfOnset,
            String prevalenceClass,
            String prevalenceType,
            String prevalenceArea
    ) {}

    public record GeoPrevalence(
            String area,
            String prevalenceClass,
            double value,
            boolean validated,
            int barPercent
    ) {}

    public record GeoGroup(
            String type,
            double max,
            List<GeoPrevalence> rows
    ) {}

    public record PhenotypeItem(
            String hpoId,
            String label,
            boolean translated,
            Integer frequencyRank,
            String frequencyId
    ) {}

    public record GeneItem(
            String symbol,
            String name,
            String associationType,
            String associationStatus,
            String hgncId,
            String ensemblId,
            String uniprotId,
            String omimId,
            List<String> pmids,
            String fromDiseaseSlug,
            String fromDiseaseLabel
    ) {}

    public record TrialLocationItem(
            String facility,
            String city,
            String country
    ) {}

    public record TrialItem(
            String nctId,
            String title,
            String status,
            String phase,
            String leadSponsor,
            String sponsorClass,
            String startDate,
            String lastUpdate,
            List<TrialLocationItem> locations,
            List<String> countries
    ) {}

    public record DrugItem(
            String agency,
            String medicineName,
            String activeSubstance,
            String status,
            String designationDate,
            String url,
            String matchedOn
    ) {}

    public record ActivityItem(
            String kind,
            String date,
            String identifier,
            String title,
            String subtitle,
            String url
    ) {}

    public record OrganizationItem(
            String name,
            String website,
            String country,
            String patientRegistryUrl,
            String expertDirectoryUrl
    ) {}

    public record RelatedDisease(
            String slug,
            String orphaCode,
            String label
    ) {}

    public record ClassificationContext(
            String classificationName,
            List<RelatedDisease> parents,
            List<RelatedDisease> children
    ) {}

    public record OtherLanguageLabel(
            String lang,
            List<String> labels
    ) {}

    public record HomeRecentTrial(
            String diseaseSlug,
            String diseaseOrpha,
            String diseaseLabel,
            String nctId,
            String trialTitle,
            String trialStatus,
            String lastUpdate
    ) {}

    public record HomeRecentDrug(
            String diseaseSlug,
            String diseaseOrpha,
            String diseaseLabel,
            String medicineName,
            String activeSubstance,
            String designationDate,
            String agency
    ) {}

    public record HomeRecentUpdates(
            List<HomeRecentTrial> trials,
            List<HomeRecentDrug> drugs
    ) {}

    public record DiseaseDetail(
            UUID id,
            String slug,
            String orphaCode,
            String diseaseType,
            String status,
            String expertLink,
            String preferredLabel,
            String labelLang,
            List<String> synonyms,
            String sanitizedDefinition,
            String definitionLang,
            KeyFacts keyFacts,
            List<GeoGroup> geography,
            List<PhenotypeItem> phenotypes,
            List<GeneItem> genes,
            List<GeneItem> subtypeGenes,
            List<TrialItem> trials,
            List<DrugItem> drugs,
            List<ActivityItem> recentActivity,
            List<OrganizationItem> organizations,
            List<ClassificationContext> classifications,
            List<OtherLanguageLabel> otherLanguages,
            String japanDesignation,
            List<XrefItem> xrefs,
            String attribution,
            String sourceVersion,
            OffsetDateTime retrievedAt
    ) {}

    public record IngestRunItem(
            int id,
            String sourceName,
            String licenseSpdx,
            OffsetDateTime startedAt,
            OffsetDateTime finishedAt,
            String status,
            String artifactSha256,
            String sourceVersion,
            String recordCountsJson,
            String error
    ) {}

    public record CatalogStats(
            long activeDiseases,
            long retiredDiseases,
            long totalSources,
            long totalIngestRuns,
            long failedIngestRuns
    ) {}
}
