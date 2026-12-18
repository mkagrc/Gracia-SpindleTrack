package com.example.spindletrack_android.data.registration

import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.api.ShopRegistrationRequestDto
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

object RegistrationMultipart {
    fun registerParts(
        payload: ShopRegistrationRequestDto,
        documents: List<PendingDocument>
    ): List<MultipartBody.Part> {
        val parts = mutableListOf<MultipartBody.Part>()
        val json = SessionJson.json.encodeToString(ShopRegistrationRequestDto.serializer(), payload)
        parts += MultipartBody.Part.createFormData(
            "shop",
            null,
            json.toRequestBody("application/json".toMediaType())
        )
        documents.forEach { document ->
            parts += documentPart("documents", document)
            parts += textPart("documentTypes", document.documentType)
        }
        return parts
    }

    fun resubmitParts(
        payload: ShopRegistrationRequestDto,
        documents: List<PendingDocument>
    ): List<MultipartBody.Part> = registerParts(payload, documents)

    fun replacementParts(
        documentType: String,
        file: PickedRegistrationFile
    ): List<MultipartBody.Part> {
        val document = PendingDocument(
            documentType = documentType,
            fileName = file.name,
            mimeType = file.mimeType,
            sizeBytes = file.sizeBytes,
            bytes = file.bytes
        )
        return listOf(
            documentPart("document", document),
            textPart("documentType", documentType)
        )
    }

    private fun documentPart(name: String, document: PendingDocument): MultipartBody.Part {
        val mediaType = document.mimeType
            ?.takeIf { it.isNotBlank() }
            ?.toMediaTypeOrNull()
            ?: "application/octet-stream".toMediaType()
        return MultipartBody.Part.createFormData(
            name,
            document.fileName,
            document.bytes.toRequestBody(mediaType)
        )
    }

    private fun textPart(name: String, value: String): MultipartBody.Part =
        MultipartBody.Part.createFormData(
            name,
            null,
            value.toRequestBody("text/plain".toMediaType())
        )
}
