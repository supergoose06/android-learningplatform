package com.example.learningbackend

import jakarta.servlet.http.HttpServletRequest
import org.springframework.core.io.FileSystemResource
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.server.ResponseStatusException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Paths
import java.util.UUID


data class Enrollment(val mode: String)
data class TitleChange(val title: String)

@RestController
@RequestMapping("/api")
class PlatformController(private val jdbc: JdbcTemplate, private val accounts: Accounts) {
    private val materialDir = Paths.get("uploads/materials").toAbsolutePath()

    @PostMapping("/auth/register")
    fun register(@RequestBody credentials: Credentials): Map<String, Any> {
        accounts.create(credentials, "STUDENT")
        return success(accounts.login(credentials))
    }

    @PostMapping("/auth/login")
    fun login(@RequestBody credentials: Credentials) = success(accounts.login(credentials))

    @GetMapping("/enrollments")
    fun enrollments(request: HttpServletRequest) = success(
        jdbc.queryForList(
            "SELECT course_id, mode, created_at FROM platform_enrollments WHERE user_id = ? ORDER BY created_at DESC",
            accounts.require(request).id
        )
    )

    @PostMapping("/courses/{courseId}/enroll")
    fun enroll(
        request: HttpServletRequest,
        @PathVariable courseId: Long,
        @RequestBody enrollment: Enrollment
    ): Map<String, Any> {
        val account = accounts.require(request)
        if (account.role != "STUDENT") {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "仅学生账号可购买或订阅课程")
        }
        val mode = enrollment.mode.trim().uppercase()
        if (mode !in setOf("PURCHASE", "SUBSCRIBE")) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "不支持的加入方式")
        }
        val affected = jdbc.update(
            """INSERT INTO platform_enrollments(user_id, course_id, mode)
               SELECT ?, id, ? FROM courses WHERE id = ? AND is_published = 1
               ON DUPLICATE KEY UPDATE mode = VALUES(mode)""",
            account.id, mode, courseId
        )
        if (affected == 0) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "课程不存在或已下架")
        }
        return success(mapOf("course_id" to courseId, "mode" to mode, "enrolled" to true))
    }

    @GetMapping("/admin/students")
    fun students(request: HttpServletRequest): Map<String, Any> {
        accounts.require(request, admin = true)
        val users = jdbc.queryForList("SELECT id, username FROM platform_users WHERE role='STUDENT' ORDER BY id")
        val courses = jdbc.queryForList(
            """SELECT e.user_id, e.course_id, c.title, e.mode,
               (SELECT COUNT(*) FROM platform_progress p WHERE p.user_id=e.user_id
               AND p.course_id=e.course_id AND p.is_completed=1) AS completed_lessons
               FROM platform_enrollments e JOIN courses c ON c.id=e.course_id"""
        ).groupBy { (it.getValue("user_id") as Number).toLong() }
        return success(mapOf("total" to users.size, "students" to users.map {
            it + ("courses" to courses[(it.getValue("id") as Number).toLong()].orEmpty())
        }))
    }

    @GetMapping("/courses/{courseId}/materials")
    fun materials(request: HttpServletRequest, @PathVariable courseId: Long): Map<String, Any> {
        accounts.requireCourse(request, courseId)
        return success(jdbc.queryForList("SELECT id, title FROM platform_materials WHERE course_id=? ORDER BY id", courseId))
    }

    @PostMapping("/admin/materials")
    fun uploadMaterial(
        request: HttpServletRequest,
        @RequestParam("course_id") courseId: Long,
        @RequestParam title: String,
        @RequestParam file: MultipartFile
    ): Map<String, Any> {
        accounts.require(request, admin = true)
        val name = title.trim()
        if (name.length !in 1..200 || file.isEmpty) throw ResponseStatusException(HttpStatus.BAD_REQUEST)
        if (jdbc.queryForList("SELECT 1 FROM courses WHERE id=?", courseId).isEmpty()) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND)
        }
        Files.createDirectories(materialDir)
        val key = UUID.randomUUID().toString()
        val path = materialDir.resolve(key)
        try {
            file.inputStream.use { Files.copy(it, path) }
            jdbc.update("INSERT INTO platform_materials(course_id, title, file_key) VALUES (?,?,?)", courseId, name, key)
        } catch (e: Exception) {
            Files.deleteIfExists(path)
            throw e
        }
        return success(true)
    }

    @GetMapping("/materials/{id}/file")
    fun download(request: HttpServletRequest, @PathVariable id: Long): ResponseEntity<FileSystemResource> {
        accounts.require(request)
        val row = jdbc.queryForList("SELECT course_id, title, file_key FROM platform_materials WHERE id=?", id)
            .firstOrNull() ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)
        accounts.requireCourse(request, (row.getValue("course_id") as Number).toLong())
        val resource = FileSystemResource(materialDir.resolve(row.getValue("file_key") as String))
        if (!resource.isReadable) throw ResponseStatusException(HttpStatus.NOT_FOUND)
        val title = row.getValue("title") as String
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header("Content-Disposition", ContentDisposition.attachment().filename(title, StandardCharsets.UTF_8).build().toString())
            .body(resource)
    }

    @PatchMapping("/admin/lessons/{id}")
    fun rename(request: HttpServletRequest, @PathVariable id: Long, @RequestBody change: TitleChange): Map<String, Any> {
        accounts.require(request, admin = true)
        val title = change.title.trim()
        if (title.length !in 1..150) throw ResponseStatusException(HttpStatus.BAD_REQUEST)
        if (jdbc.update("UPDATE lessons SET title=? WHERE id=?", title, id) == 0) throw ResponseStatusException(HttpStatus.NOT_FOUND)
        return success(true)
    }

    @DeleteMapping("/admin/courses/{id}")
    fun removeCourse(request: HttpServletRequest, @PathVariable id: Long): Map<String, Any> {
        accounts.require(request, admin = true)
        if (jdbc.update("UPDATE courses SET is_published=0 WHERE id=? AND is_published=1", id) == 0) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND)
        }
        return success(true)
    }

    @DeleteMapping("/admin/lessons/{id}/video")
    fun removeVideo(request: HttpServletRequest, @PathVariable id: Long): Map<String, Any> {
        accounts.require(request, admin = true)
        if (jdbc.update("UPDATE lessons SET video_url='' WHERE id=?", id) == 0) throw ResponseStatusException(HttpStatus.NOT_FOUND)
        return success(true)
    }

    private fun success(data: Any) = mapOf("code" to 0, "data" to data)
}