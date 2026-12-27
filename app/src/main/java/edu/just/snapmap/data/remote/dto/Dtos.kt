package edu.just.snapmap.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CategoryDto(
    val id: Int,
    val name: String,
    @SerialName("sort_order") val sortOrder: Int = 0,
)

@Serializable
data class PoiRowDto(
    val id: String,
    val title: String,
    val description: String? = null,
    @SerialName("category_id") val categoryId: Int,
    @SerialName("category_name") val categoryName: String,
    val lat: Double,
    val lng: Double,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("creator_name") val creatorName: String? = null,
    @SerialName("photo_count") val photoCount: Long = 0,
    @SerialName("cover_path") val coverPath: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("distance_m") val distanceM: Double? = null,
)

@Serializable
data class PhotoDto(
    val id: String,
    @SerialName("storage_path") val storagePath: String,
    val width: Int? = null,
    val height: Int? = null,
    val position: Int = 0,
)

@Serializable
data class AuthorDto(
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_path") val avatarPath: String? = null,
)

@Serializable
data class PoiRefDto(val id: String, val title: String)

@Serializable
data class PostDto(
    val id: String,
    @SerialName("poi_id") val poiId: String,
    @SerialName("user_id") val userId: String,
    val caption: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val author: AuthorDto? = null,
    val poi: PoiRefDto? = null,
    val photos: List<PhotoDto> = emptyList(),
)

@Serializable
data class ProfileDto(
    val id: String,
    @SerialName("display_name") val displayName: String,
    val bio: String? = null,
    @SerialName("avatar_path") val avatarPath: String? = null,
    val onboarded: Boolean = false,
)
