package com.lagradost.cloudstream3.plugins

import com.fasterxml.jackson.annotation.JsonProperty
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A repository the user added. Kept in the plugin package so the storage layer owns it. */
@Serializable
data class RepositoryData(
    @JsonProperty("iconUrl") @SerialName("iconUrl") val iconUrl: String?,
    @JsonProperty("name") @SerialName("name") val name: String,
    @JsonProperty("url") @SerialName("url") val url: String,
    @JsonProperty("description") @SerialName("description") val description: String? = null,
) {
    constructor(name: String, url: String) : this(null, name, url, null)
    constructor(iconUrl: String?, name: String, url: String) : this(iconUrl, name, url, null)
}

const val REPOSITORIES_KEY = "REPOSITORIES_KEY"
