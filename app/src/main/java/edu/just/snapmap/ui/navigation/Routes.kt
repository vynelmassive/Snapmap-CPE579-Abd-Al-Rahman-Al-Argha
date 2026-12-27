package edu.just.snapmap.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object MapRoute

@Serializable data class PoiDetailsRoute(val poiId: String)

@Serializable data class PhotoViewerRoute(val poiId: String, val startIndex: Int = 0)

@Serializable data class LoginRoute(val openProfile: Boolean = false)
@Serializable data class RegisterRoute(val openProfile: Boolean = false)
@Serializable data class OnboardingRoute(val openProfile: Boolean = false)

@Serializable data object ProfileRoute
@Serializable data object EditProfileRoute
@Serializable data class CreatePoiRoute(val lat: Double, val lng: Double)
@Serializable data class UploadPostRoute(val poiId: String? = null)
