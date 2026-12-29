package io.blocktics.apps.morbirari.api;

import io.blocktics.apps.morbirari.api.MorbiRariModels.SearchResult;

public interface MorbiRariSearchService {
    SearchResult search(String query, String lang, int limit);
    boolean isMeilisearchHealthy();
}
