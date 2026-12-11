package com.example.learningbackend

import jakarta.servlet.http.HttpServletRequest
import org.springframework.core.env.Environment
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class Credentials(val username: String, val password: String)
data class Account(val id: Long, val username: String, val role: String)

@Component
class Accounts(private val jdbc: JdbcTemplate) {
    private fun derive(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 600_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun create(credentials: Credentials, role: String) {
        val username = credentials.username.trim()
        if (username.length !in 3..80 || credentials.password.length !in 8..128) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "用户名需 3–80 字符，密码需 8–128 字符")
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val encoder = Base64.getEncoder()
        val hash = encoder.encodeToString(salt) + ":" + encoder.encodeToString(derive(credentials.password, salt))
        try {
            jdbc.update("INSERT INTO platform_users(username,password_hash,role) VALUES (?,?,?)", username, hash, role)
        } catch (e: org.springframework.dao.DuplicateKeyException) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "用户名已存在")
        }
    }

    fun login(credentials: Credentials): Map<String, Any> {
        if (credentials.password.length !in 8..128) denied()
        val row = jdbc.queryForList("SELECT * FROM platform_users WHERE username=?", credentials.username.trim())
            .firstOrNull() ?: denied()
        val (salt, hash) = (row.getValue("password_hash") as String).split(":")
        val decoder = Base64.getDecoder()
        if (!MessageDigest.isEqual(decoder.decode(hash), derive(credentials.password, decoder.decode(salt)))) denied()
        val token = UUID.randomUUID().toString()
        val id = (row.getValue("id") as Number).toLong()
        jdbc.update("INSERT INTO platform_sessions VALUES (?,?,DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 12 HOUR))", token, id)
        return mapOf("token" to token, "role" to row.getValue("role")!!, "username" to row.getValue("username")!!)
    }

    fun require(request: HttpServletRequest, admin: Boolean = false): Account {
        val header = request.getHeader("Authorization") ?: denied()
        if (!header.startsWith("Bearer ")) denied()
        val account = jdbc.query(
            "SELECT u.id,u.username,u.role FROM platform_sessions s JOIN platform_users u ON u.id=s.user_id WHERE s.token=? AND s.expires_at>CURRENT_TIMESTAMP",
            { rs, _ -> Account(rs.getLong("id"), rs.getString("username"), rs.getString("role")) },
            header.removePrefix("Bearer ")
        ).firstOrNull() ?: denied()
        if (admin && account.role != "ADMIN") throw ResponseStatusException(HttpStatus.FORBIDDEN)
        return account
    }

    fun requireCourse(request: HttpServletRequest, courseId: Long): Account {
        val account = require(request)
        if (jdbc.queryForList("SELECT 1 FROM courses WHERE id=? AND is_published=1", courseId).isEmpty()) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND)
        }
        if (account.role == "ADMIN") return account
        val count = jdbc.queryForObject(
            "SELECT COUNT(*) FROM platform_enrollments WHERE user_id=? AND course_id=?",
            Long::class.java, account.id, courseId
        )
        if (count == 0L) throw ResponseStatusException(HttpStatus.FORBIDDEN, "请先加入课程")
        return account
    }

    private fun denied(): Nothing = throw ResponseStatusException(HttpStatus.UNAUTHORIZED)
}

@Configuration
class InitialAdmin {
    @Bean
    fun createInitialAdmin(
        accounts: Accounts,
        jdbc: JdbcTemplate,
        environment: Environment
    ) = ApplicationRunner {
        val username = environment.getProperty("PLATFORM_ADMIN_USERNAME").orEmpty()
        val password = environment.getProperty("PLATFORM_ADMIN_PASSWORD").orEmpty()
        if (username.isNotBlank() && password.isNotBlank() &&
            jdbc.queryForObject("SELECT COUNT(*) FROM platform_users WHERE role='ADMIN'", Long::class.java) == 0L
        ) {
            accounts.create(Credentials(username, password), "ADMIN")
        }
    }
}


