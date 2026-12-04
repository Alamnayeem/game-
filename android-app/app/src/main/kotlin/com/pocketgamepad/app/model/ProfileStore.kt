package com.pocketgamepad.app.model

import java.io.File

/** Persists profiles as <id>.json files in [dir]. Plain java.io so it is unit-testable on the JVM. */
class ProfileStore(private val dir: File) {
    init { dir.mkdirs() }

    fun list(): List<Profile> =
        (dir.listFiles { f -> f.isFile && f.extension == "json" } ?: emptyArray())
            .mapNotNull { f ->
                try { ProfileJson.fromJson(f.readText(Charsets.UTF_8)).copy(id = f.nameWithoutExtension) }
                catch (e: Exception) { null } // corrupt file is skipped, never crashes the app
            }
            .sortedBy { it.name.lowercase() }

    fun save(p: Profile) {
        require(Regex("^[A-Za-z0-9-]{1,40}$").matches(p.id)) { "bad profile id" }
        val dest = File(dir, "${p.id}.json")
        val tmp = File(dir, "${p.id}.tmp")
        tmp.writeText(ProfileJson.toJson(p), Charsets.UTF_8)
        if (!tmp.renameTo(dest)) { dest.delete(); check(tmp.renameTo(dest)) { "could not save profile" } }
    }

    fun delete(id: String) { File(dir, "$id.json").delete() }

    fun uniqueName(base: String): String {
        val names = list().map { it.name.lowercase() }.toSet()
        if (base.lowercase() !in names) return base
        var i = 2
        while ("$base $i".lowercase() in names) i++
        return "$base $i"
    }
}
