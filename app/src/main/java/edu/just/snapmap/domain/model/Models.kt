package edu.just.snapmap.domain.model

import java.time.Instant

data class GeoPoint(val lat: Double, val lng: Double)

data class MapBounds(val south: Double, val west: Double, val north: Double, val east: Double)

data class Category(val id: Int, val name: String)

data class Poi(
    val id: String,
    val title: String,
    val description: String?,
    val categoryId: Int,
    val categoryName: String,
    val location: GeoPoint,
    val creatorId: String?,
    val creatorName: String?,
    val photoCount: Int,
    val coverUrl: String?,
    val createdAt: Instant?,
    val distanceMeters: Double?,
)

data class Photo(val id: String, val url: String, val width: Int?, val height: Int?)

data class Post(
    val id: String,
    val poiId: String,
    val poiTitle: String?,
    val authorId: String,
    val authorName: String?,
    val authorAvatarUrl: String?,
    val caption: String?,
    val createdAt: Instant?,
    val photos: List<Photo>,
)

data class GalleryPhoto(val photo: Photo, val post: Post)

fun List<Post>.toGallery(): List<GalleryPhoto> = flatMap { post -> post.photos.map { GalleryPhoto(it, post) } }

data class Profile(
    val id: String,
    val displayName: String,
    val bio: String?,
    val avatarUrl: String?,
    val onboarded: Boolean,
)
