package com.lx.tracklist.data.remote

internal fun fakeSoftwareProviders(
    wikidataSearch: suspend (query: String, limit: Int) -> Result<List<WikidataSoftwareEntity>> = { _, _ -> Result.success(emptyList()) },
    wikidataEntity: suspend (qid: String) -> Result<WikidataSoftwareEntity?> = { Result.success(null) },
    wikidataLabels: suspend (ids: Collection<String>) -> Result<Map<String, String>> = { Result.success(emptyMap()) },
    wikipediaIntro: suspend (title: String) -> Result<WikipediaIntro?> = { Result.success(null) },
    flathubSearch: suspend (query: String, limit: Int) -> Result<List<FlathubApp>> = { _, _ -> Result.success(emptyList()) },
    flathubApp: suspend (id: String) -> Result<FlathubApp?> = { Result.success(null) },
    appStoreSearch: suspend (query: String, limit: Int, beforeRequest: (suspend () -> Unit)?) -> Result<List<AppStoreApp>> = { _, _, _ -> Result.success(emptyList()) },
    appStoreLookup: suspend (id: String, beforeRequest: (suspend () -> Unit)?) -> Result<AppStoreApp?> = { _, _ -> Result.success(null) },
    wikidataByStatement: suspend (prop: String, value: String) -> Result<String?> = { _, _ -> Result.success(null) },
    wikidataBrowse: suspend (srsearch: String, offset: Int, limit: Int) -> Result<WikidataBrowsePage> = { _, _, _ ->
        Result.success(WikidataBrowsePage(emptyList(), hasMore = false))
    },
    wikidataBrowseReleasedIn: suspend (year: Int, offset: Int, limit: Int) -> Result<WikidataBrowsePage> = { _, _, _ ->
        Result.success(WikidataBrowsePage(emptyList(), hasMore = false))
    }
): SoftwareProviders = SoftwareProviders(
    wikidataBrowse = wikidataBrowse,
    wikidataBrowseReleasedIn = wikidataBrowseReleasedIn,
    wikidataByStatement = wikidataByStatement,
    wikidataSearch = wikidataSearch,
    wikidataEntity = wikidataEntity,
    wikidataLabels = wikidataLabels,
    wikipediaIntro = wikipediaIntro,
    flathubSearch = flathubSearch,
    flathubApp = flathubApp,
    appStoreSearch = appStoreSearch,
    appStoreLookup = appStoreLookup
)
