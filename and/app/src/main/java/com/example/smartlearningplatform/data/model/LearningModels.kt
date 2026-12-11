package com.example.learningplatform.data.model

data class ApiResponse<T>(
    val code: Int,
    val message: String? = null,
    val data: T? = null
)

data class CourseDto(
    val id: Long,
    val title: String,
    val category: String,
    val description: String?,
    val price: Double
)

data class LessonDto(
    val id: Long,
    val course_id: Long,
    val module_id: Int,
    val module_name: String,
    val title: String,
    val video_url: String,
    val duration_sec: Int
)

data class ProgressRequest(
    val course_id: Long,
    val lesson_id: Long,
    val watched_sec: Int,
    val is_completed: Int
)
