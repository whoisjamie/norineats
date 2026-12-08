package uz.norineats.core.database

import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

fun PreparedStatement.uuid(index: Int, value: UUID?) {
    if (value == null) setObject(index, null) else setObject(index, value)
}

fun PreparedStatement.instant(index: Int, value: Instant?) {
    if (value == null) setTimestamp(index, null) else setTimestamp(index, Timestamp.from(value))
}

fun ResultSet.uuid(name: String): UUID = getObject(name, UUID::class.java)

fun ResultSet.uuidOrNull(name: String): UUID? = getObject(name) as? UUID

fun ResultSet.stringOrNull(name: String): String? = getString(name)

fun ResultSet.longOrNull(name: String): Long? = getObject(name)?.let { (it as Number).toLong() }

