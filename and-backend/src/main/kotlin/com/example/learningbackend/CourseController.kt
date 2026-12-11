package com.example.learningbackend

import jakarta.servlet.http.HttpServletRequest
import org.springframework.core.io.FileSystemResource
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.server.ResponseStatusException
import java.nio.file.Files
import java.nio.file.Paths
import java.util.UUID

data class ProgressReq(
    val course_id: Long,
    val lesson_id: Long,
    val watched_sec: Int,
    val is_completed: Int = 0
)

@RestController
@RequestMapping("/api")
class CourseController(private val jdbc: JdbcTemplate, private val accounts: Accounts) {

    @GetMapping("/courses")
    fun listCourses(): Map<String, Any?> {
        val rows = jdbc.queryForList(
            "SELECT id, title, category, description, price FROM courses WHERE is_published = 1"
        )
        return mapOf("code" to 0, "data" to rows)
    }

    @GetMapping("/courses/top-subscribed")
    fun topSubscribed(): Map<String, Any?> {
        val rows = jdbc.queryForList(
            """SELECT c.id, c.title, c.category, c.price, COUNT(e.user_id) AS subscribe_count
               FROM courses c
               LEFT JOIN platform_enrollments e ON e.course_id = c.id AND e.mode = 'SUBSCRIBE'
               WHERE c.is_published = 1
               GROUP BY c.id, c.title, c.category, c.price
               ORDER BY subscribe_count DESC, c.id ASC
               LIMIT 5"""
        )
        return mapOf("code" to 0, "data" to rows)
    }

    @GetMapping("/courses/{courseId}/lessons")
    fun listLessons(request: HttpServletRequest, @PathVariable courseId: Long): Map<String, Any?> {
        accounts.requireCourse(request, courseId)
        val rows = jdbc.queryForList(
            "SELECT id, course_id, module_id, module_name, title, video_url, duration_sec, sort_order " +
                    "FROM lessons WHERE course_id = ? AND LENGTH(TRIM(video_url)) > 0 ORDER BY module_id, sort_order, id",
            courseId
        )
        return mapOf("code" to 0, "data" to rows)
    }

    @PostMapping("/progress")
    fun reportProgress(request: HttpServletRequest, @RequestBody req: ProgressReq): Map<String, Any?> {
        val account = accounts.requireCourse(request, req.course_id)
        if (jdbc.queryForList(
                "SELECT 1 FROM lessons WHERE id=? AND course_id=? AND LENGTH(TRIM(video_url)) > 0",
                req.lesson_id, req.course_id
            ).isEmpty()
        ) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND)
        }
        jdbc.update(
            "INSERT INTO platform_progress (user_id, course_id, lesson_id, watched_sec, is_completed) " +
                    "VALUES (?, ?, ?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE " +
                    "watched_sec = GREATEST(watched_sec, VALUES(watched_sec)), " +
                    "is_completed = GREATEST(is_completed, VALUES(is_completed))",
            account.id, req.course_id, req.lesson_id, req.watched_sec, req.is_completed
        )
        return mapOf("code" to 0, "message" to "进度已保存")
    }

    @GetMapping("/lessons/{lessonId}/video")
    fun video(request: HttpServletRequest, @PathVariable lessonId: Long): ResponseEntity<FileSystemResource> {
        accounts.require(request)
        val row = jdbc.queryForList("SELECT course_id, video_url FROM lessons WHERE id=?", lessonId)
            .firstOrNull() ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)
        accounts.requireCourse(request, (row.getValue("course_id") as Number).toLong())
        val url = row["video_url"] as? String ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)
        val filename = url.removePrefix("/videos/").removePrefix("videos/")
        if (!Regex("[a-zA-Z0-9_.-]+\\.mp4", RegexOption.IGNORE_CASE).matches(filename)) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND)
        }
        val videoDir = Paths.get("uploads/videos").toAbsolutePath().normalize()
        val resolved = videoDir.resolve(filename).normalize()
        if (!resolved.startsWith(videoDir)) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND)
        }
        val resource = FileSystemResource(resolved)
        if (!resource.isReadable) throw ResponseStatusException(HttpStatus.NOT_FOUND)
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("video/mp4")).body(resource)
    }

    @PostMapping("/admin/upload-video")
    fun uploadVideo(
        request: HttpServletRequest,
        @RequestParam("course_id") courseId: Long,
        @RequestParam("module_id", defaultValue = "1") moduleId: Int,
        @RequestParam("module_name", defaultValue = "新模块") moduleName: String,
        @RequestParam("title") title: String,
        @RequestParam("file") file: MultipartFile
    ): Map<String, Any?> {
        accounts.require(request, admin = true)
        val name = title.trim()
        if (name.length !in 1..150 || file.isEmpty || !file.originalFilename.orEmpty().endsWith(".mp4", ignoreCase = true)) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST)
        }
        if (jdbc.queryForList("SELECT 1 FROM courses WHERE id=?", courseId).isEmpty()) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND)
        }
        val videoDir = Paths.get("uploads/videos").toAbsolutePath()
        Files.createDirectories(videoDir)
        val savedName = "${UUID.randomUUID()}.mp4"
        val target = videoDir.resolve(savedName)
        val videoUrl = "/videos/$savedName"
        try {
            file.inputStream.use { Files.copy(it, target) }
            jdbc.update(
                "INSERT INTO lessons (course_id, module_id, module_name, title, video_url, duration_sec, sort_order) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?)",
                courseId, moduleId, moduleName, name, videoUrl, 0, 99
            )
        } catch (e: Exception) {
            Files.deleteIfExists(target)
            throw e
        }
        return mapOf("code" to 0, "data" to mapOf("video_url" to videoUrl, "title" to name))
    }
}