package com.example.epubreader.data.readium

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.net.toUri
import com.example.epubreader.data.db.BookDao
import com.example.epubreader.data.db.BookEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.cover
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.toUrl
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.streamer.PublicationOpener
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BookImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val assetRetriever: AssetRetriever,
    private val publicationOpener: PublicationOpener,
    private val bookDao: BookDao
) {

    suspend fun import(sourceUri: Uri): Result<String> {
        return try {
            Result.success(doImport(sourceUri))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun doImport(sourceUri: Uri): String = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val booksDir = File(context.filesDir, "books").apply { mkdirs() }
        val destFile = File(booksDir, "$id.epub")

        // Copy from SAF URI to internal storage
        context.contentResolver.openInputStream(sourceUri)!!.use { input ->
            destFile.outputStream().use { output -> input.copyTo(output) }
        }

        val fileUrl = destFile.toUri().toUrl()!! as AbsoluteUrl

        val asset = assetRetriever.retrieve(fileUrl).getOrElse {
            destFile.delete()
            throw Exception("Cannot retrieve asset: $it")
        }

        val publication = publicationOpener.open(asset, allowUserInteraction = false).getOrElse {
            destFile.delete()
            throw Exception("Cannot open publication: $it")
        }

        val title: String
        val author: String?
        val coverPath: String?
        try {
            title = publication.metadata.title ?: "Untitled"
            author = publication.metadata.authors.firstOrNull()?.name
            coverPath = extractAndSaveCover(publication, id)
        } finally {
            publication.close()
        }

        bookDao.insert(
            BookEntity(
                id = id,
                title = title,
                author = author,
                coverPath = coverPath,
                filePath = destFile.absolutePath,
                lastLocatorJson = null,
                addedAt = System.currentTimeMillis(),
                lastOpenedAt = null
            )
        )
        id
    }

    private suspend fun extractAndSaveCover(publication: Publication, id: String): String? {
        val bitmap = publication.cover() ?: return null
        val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
        val coverFile = File(coversDir, "$id.png")
        val resized = Bitmap.createScaledBitmap(bitmap, 120, 200, true)
        FileOutputStream(coverFile).use { fos ->
            resized.compress(Bitmap.CompressFormat.PNG, 80, fos)
        }
        return coverFile.absolutePath
    }
}
