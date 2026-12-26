package com.duyuni.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.duyuni.app.model.Person
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonDao {
    @Query("SELECT * FROM people WHERE userId = :userId AND isDeleted = 0 ORDER BY firstName COLLATE NOCASE ASC")
    fun getPeopleForUser(userId: String): Flow<List<Person>>

    @Query("SELECT * FROM people WHERE id = :id AND isDeleted = 0 LIMIT 1")
    fun getPersonById(id: String): Flow<Person?>

    @Query("SELECT * FROM people WHERE userId = :userId AND isDeleted = 0")
    suspend fun getPeopleListDirect(userId: String): List<Person>

    @Query("SELECT * FROM people WHERE userId = :userId AND id IN (:ids)")
    suspend fun getPeopleByIdsIncludingDeletedDirect(userId: String, ids: List<String>): List<Person>

    @Query("SELECT * FROM people WHERE id = :id LIMIT 1")
    suspend fun getPersonByIdDirect(id: String): Person?

    @Query("SELECT * FROM people WHERE userId = :userId")
    suspend fun getAllPeopleListDirect(userId: String): List<Person>

    @Query("SELECT * FROM people WHERE userId = :userId AND isDirty = 1")
    suspend fun getDirtyPeople(userId: String): List<Person>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPersonRaw(person: Person)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPeopleRaw(people: List<Person>)

    @Update
    suspend fun updatePersonRaw(person: Person)

    suspend fun insertPerson(person: Person) = insertPersonRaw(person.copy(isDirty = true))

    suspend fun insertPeople(people: List<Person>) = insertPeopleRaw(people.map { it.copy(isDirty = true) })

    suspend fun insertSyncedPeople(people: List<Person>) = insertPeopleRaw(people.map { it.copy(isDirty = false) })

    suspend fun updatePerson(person: Person) = updatePersonRaw(person.copy(isDirty = true))

    @Query("UPDATE people SET isDirty = 0 WHERE id = :id")
    suspend fun markPersonClean(id: String)

    @Query("UPDATE people SET isDirty = 0 WHERE id IN (:ids)")
    suspend fun markPeopleClean(ids: List<String>)

    @Query("UPDATE people SET isDirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markPersonCleanIfUnchanged(id: String, updatedAt: Long): Int

    @Query("UPDATE people SET isDirty = 1 WHERE id IN (:ids)")
    suspend fun markPeopleDirty(ids: List<String>)

    @Query("UPDATE people SET isDirty = 1 WHERE userId = :userId")
    suspend fun markAllPeopleDirtyForUser(userId: String)

    @Query("UPDATE people SET isDeleted = 1, updatedAt = :timestamp, isDirty = 1 WHERE id = :id AND isDeleted = 0")
    suspend fun markPersonDeleted(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM people WHERE id = :id")
    suspend fun hardDeletePerson(id: String): Int

    @Query("DELETE FROM people WHERE id IN (:ids)")
    suspend fun hardDeletePeople(ids: List<String>): Int

    @Query("DELETE FROM people WHERE userId = :userId")
    suspend fun deleteAllPeopleForUser(userId: String)

    @Query("DELETE FROM people WHERE userId = :userId AND isDeleted = 1 AND updatedAt < :cutoffTimestamp")
    suspend fun purgeOldTombstones(userId: String, cutoffTimestamp: Long): Int

    @Query("DELETE FROM people WHERE userId = :userId AND isDeleted = 1 AND isDirty = 0 AND updatedAt < :cutoffTimestamp")
    suspend fun purgeOldCleanTombstones(userId: String, cutoffTimestamp: Long): Int

    @Query("UPDATE people SET isArchived = 1, updatedAt = :timestamp, isDirty = 1 WHERE id = :id")
    suspend fun archivePerson(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE people SET isArchived = 0, updatedAt = :timestamp, isDirty = 1 WHERE id = :id")
    suspend fun restorePerson(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE people SET isArchived = 1, updatedAt = :timestamp, isDirty = 1 WHERE id IN (:ids)")
    suspend fun archivePeople(ids: List<String>, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE people SET isArchived = 0, updatedAt = :timestamp, isDirty = 1 WHERE id IN (:ids)")
    suspend fun restorePeople(ids: List<String>, timestamp: Long = System.currentTimeMillis())
}
