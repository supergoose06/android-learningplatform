package com.example.learningbackend

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException

data class DiscussionInput(val body: String, val parentId: Long? = null)

@RestController
@RequestMapping("/api/courses/{courseId}/modules/{moduleId}/discussion")
class DiscussionController(private val jdbc: JdbcTemplate, private val accounts: Accounts) {
    @GetMapping
    fun list(request: HttpServletRequest, @PathVariable courseId: Long, @PathVariable moduleId: Int): Map<String, Any> {
        accounts.requireCourse(request, courseId)
        requireVisibleModule(courseId, moduleId)
        return mapOf("code" to 0, "data" to jdbc.queryForList(
            """SELECT d.id, d.parent_id, d.body, d.created_at, u.username
               FROM platform_discussion d
               JOIN platform_users u ON u.id = d.author_id
               WHERE d.course_id = ? AND d.module_id = ?
               ORDER BY d.id""",
            courseId, moduleId
        ))
    }

    @PostMapping
    fun post(
        request: HttpServletRequest,
        @PathVariable courseId: Long,
        @PathVariable moduleId: Int,
        @RequestBody input: DiscussionInput
    ): Map<String, Any> {
        val account = accounts.requireCourse(request, courseId)
        val body = input.body.trim()
        if (body.length !in 1..2000) throw ResponseStatusException(HttpStatus.BAD_REQUEST)
        requireVisibleModule(courseId, moduleId)
        if (input.parentId != null && jdbc.queryForList(
                "SELECT 1 FROM platform_discussion WHERE id = ? AND course_id = ? AND module_id = ?",
                input.parentId, courseId, moduleId
            ).isEmpty()
        ) throw ResponseStatusException(HttpStatus.NOT_FOUND)
        jdbc.update(
            "INSERT INTO platform_discussion(course_id, module_id, author_id, parent_id, body) VALUES (?, ?, ?, ?, ?)",
            courseId, moduleId, account.id, input.parentId, body
        )
        return mapOf("code" to 0, "data" to true)
    }

    private fun requireVisibleModule(courseId: Long, moduleId: Int) {
        val rows = jdbc.queryForList(
            "SELECT 1 FROM lessons WHERE course_id = ? AND module_id = ? AND LENGTH(TRIM(video_url)) > 0 LIMIT 1",
            courseId, moduleId
        )
        if (rows.isEmpty()) throw ResponseStatusException(HttpStatus.NOT_FOUND)
    }
}