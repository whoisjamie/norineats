package uz.norineats.core

import kotlinx.serialization.Serializable

@Serializable
data class IdResponse(val id: String)

@Serializable
data class MessageResponse(val message: String)

