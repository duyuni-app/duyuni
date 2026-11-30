package com.duyuni.app.data

/**
 * Handles batch-wise / page-wise deletion of collections.
 * Continuously fetches items in pages until the collection is completely empty.
 * Any exception during fetching or batch deletion is immediately thrown and never swallowed.
 */
object FirestoreCollectionPaginator {
    suspend fun <T> deletePagesUntilEmpty(
        pageSize: Long,
        fetchPage: suspend (limit: Long) -> List<T>,
        deleteBatch: suspend (items: List<T>) -> Unit
    ): Int {
        var totalDeleted = 0
        while (true) {
            val items = fetchPage(pageSize)
            if (items.isEmpty()) {
                break
            }
            deleteBatch(items)
            totalDeleted += items.size
        }
        return totalDeleted
    }
}
