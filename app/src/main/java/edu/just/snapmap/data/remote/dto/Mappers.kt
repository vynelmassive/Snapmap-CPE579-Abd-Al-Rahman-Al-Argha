package edu.just.snapmap.data.remote.dto

import edu.just.snapmap.data.remote.SupabaseConfig
import edu.just.snapmap.domain.model.Category
import edu.just.snapmap.domain.model.GeoPoint
import edu.just.snapmap.domain.model.Photo
import edu.just.snapmap.domain.model.Poi
import edu.just.snapmap.domain.model.Post
import edu.just.snapmap.domain.model.Profile
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

fun publicStorageUrl(baseUrl: String, bucket: String, path: String): String =
    "${baseUrl.trimEnd('/')}/storage/v1/object/public/$bucket/${path.trimStart('/')}"

fun parseTimestamp(value: String?): Instant? {
    if (value.isNullOrBlank()) return null
    return try {
        OffsetDateTime.parse(value).toInstant()
    } catch (_: DateTimeParseException) {
        try { Instant.parse(value) } catch (_: DateTimeParseException) { null }
    }
}

fun CategoryDto.toDomain() = Category(id = id, name = name)

fun PoiRowDto.toDomain(baseUrl: String = SupabaseConfig.url) = Poi(
    id = id,
    title = title,
    description = description?.takeIf { it.isNotBlank() },
    categoryId = categoryId,
    categoryName = categoryName,
    location = GeoPoint(lat = lat, lng = lng),
    creatorId = createdBy,
    creatorName = creatorName,
    photoCount = photoCount.toInt(),
    coverUrl = coverPath?.let { publicStorageUrl(baseUrl, SupabaseConfig.PHOTOS_BUCKET, it) },
    createdAt = parseTimestamp(createdAt),
    distanceMeters = distanceM,
)

fun PhotoDto.toDomain(baseUrl: String = SupabaseConfig.url) = Photo(
    id = id,
    url = publicStorageUrl(baseUrl, SupabaseConfig.PHOTOS_BUCKET, storagePath),
    width = width,
    height = height,
)

fun PostDto.toDomain(baseUrl: String = SupabaseConfig.url) = Post(
    id = id,
    poiId = poiId,
    poiTitle = poi?.title,
    authorId = userId,
    authorName = author?.displayName,
    authorAvatarUrl = author?.avatarPath?.let { publicStorageUrl(baseUrl, SupabaseConfig.AVATARS_BUCKET, it) },
    caption = caption?.takeIf { it.isNotBlank() },
    createdAt = parseTimestamp(createdAt),
    photos = photos.sortedBy { it.position }.map { it.toDomain(baseUrl) },
)

fun ProfileDto.toDomain(baseUrl: String = SupabaseConfig.url) = Profile(
    id = id,
    displayName = displayName,
    bio = bio?.takeIf { it.isNotBlank() },
    avatarUrl = avatarPath?.let { publicStorageUrl(baseUrl, SupabaseConfig.AVATARS_BUCKET, it) },
    onboarded = onboarded,
)
