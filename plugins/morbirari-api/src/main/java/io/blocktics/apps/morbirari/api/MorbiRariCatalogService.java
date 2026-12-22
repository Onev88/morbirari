package io.blocktics.apps.morbirari.api;

import io.blocktics.apps.morbirari.api.MorbiRariModels.*;

import java.util.List;
import java.util.Optional;

public interface MorbiRariCatalogService {
    List<SearchHit> searchFallback(String query, String lang, int limit);
    List<SearchHit> filterByPhenotypes(List<String> hpoIds, String lang, int limit);
    Optional<DiseaseDetail> findDiseaseBySlug(String slug, String lang);
    HomeRecentUpdates getHomeRecentUpdates(String lang, int limit);
    List<OrganizationItem> searchOrganizations(String query, int limit);
    long countOrganizations();
    List<String> listActiveSlugs(int limit);
    List<IngestRunItem> listIngestRuns(int limit);
    CatalogStats getCatalogStats();
}
