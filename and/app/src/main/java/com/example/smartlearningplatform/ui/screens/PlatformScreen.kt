package com.example.smartlearningplatform.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.learningplatform.data.model.CourseDto
import com.example.learningplatform.data.model.LessonDto
import com.example.learningplatform.data.remote.NetworkClient
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import retrofit2.HttpException

@Composable
fun PlatformScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val api = NetworkClient.platform

    var session by remember { mutableStateOf<JsonObject?>(null) }
    var showAuthCard by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    var courses by remember { mutableStateOf(emptyList<CourseDto>()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("全部") }
    var onlyMyCourses by remember { mutableStateOf(false) }

    // courseId -> "PURCHASE" / "SUBSCRIBE"
    var enrolledMap by remember { mutableStateOf(emptyMap<Long, String>()) }
    var selected by remember { mutableStateOf<CourseDto?>(null) }
    var lessons by remember { mutableStateOf(emptyList<LessonDto>()) }
    var materials by remember { mutableStateOf(emptyList<JsonObject>()) }
    var students by remember { mutableStateOf<JsonObject?>(null) }
    var studying by remember { mutableStateOf(false) }

    var title by remember { mutableStateOf("") }
    var moduleIdInput by remember { mutableStateOf("1") }
    var moduleNameInput by remember { mutableStateOf("第一章 课程导论") }
    var uploadType by remember { mutableStateOf("materials") }

    var module by remember { mutableStateOf<Int?>(null) }
    var posts by remember { mutableStateOf(emptyList<JsonObject>()) }
    var replyTo by remember { mutableStateOf<Long?>(null) }
    var discussionText by remember { mutableStateOf("") }
    var materialId by remember { mutableStateOf<Long?>(null) }

    var message by remember { mutableStateOf("") }
    var confirmCourse by remember { mutableStateOf<CourseDto?>(null) }
    var confirmVideo by remember { mutableStateOf<LessonDto?>(null) }
    var removedVideo by remember { mutableStateOf<Long?>(null) }
    var busy by remember { mutableStateOf(false) }

    val auth = session?.get("token")?.asString?.let { "Bearer $it" }.orEmpty()
    val admin = session?.get("role")?.asString == "ADMIN"
    val currentUser = session?.get("username")?.asString.orEmpty()

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = ""
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                message = when (e.code()) {
                    400 -> "请检查输入内容或文件格式"
                    401 -> "登录失败或会话已过期，请先登录"
                    403 -> "当前账号没有操作权限"
                    409 -> "用户名已存在"
                    else -> "请求失败（HTTP ${e.code()}）"
                }
            } catch (e: Exception) {
                message = e.message ?: "操作失败，请重试"
            } finally {
                busy = false
            }
        }
    }

    suspend fun loadPublicCourses() {
        courses = NetworkClient.api.getCourses().data.orEmpty()
    }

    suspend fun refresh() {
        loadPublicCourses()
        if (auth.isNotBlank()) {
            val array = api.enrollments(auth).data
            val map = mutableMapOf<Long, String>()
            if (array != null) {
                for (i in 0 until array.size()) {
                    val obj = array.get(i).asJsonObject
                    map[obj.get("course_id").asLong] = obj.get("mode").asString
                }
            }
            enrolledMap = map
            if (admin) {
                students = api.students(auth).data
            }
        } else {
            enrolledMap = emptyMap()
            students = null
        }
    }

    suspend fun open(course: CourseDto) {
        selected = course
        if (auth.isBlank()) {
            lessons = emptyList()
            materials = emptyList()
            showAuthCard = true
            message = "请先登录或注册学生账号，即可购买/订阅课程、下载资料与观看视频"
            return
        }
        if (admin || course.id in enrolledMap) {
            materials = api.materials(auth, course.id).data?.map { it.asJsonObject }.orEmpty()
            lessons = NetworkClient.api.getLessons(auth, course.id).data.orEmpty()
                .filter { it.video_url.isNotBlank() }
        } else {
            materials = emptyList()
            lessons = emptyList()
        }
        if (selected?.id != course.id || lessons.none { it.module_id == module }) {
            module = null
            posts = emptyList()
            replyTo = null
            discussionText = ""
        }
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val course = selected
        if (uri != null && course != null) run {
            val name = title.trim()
            val fileBody = object : RequestBody() {
                override fun contentType() = "application/octet-stream".toMediaType()
                override fun writeTo(sink: BufferedSink) {
                    val input = context.contentResolver.openInputStream(uri) ?: error("无法读取文件")
                    input.source().use { sink.writeAll(it) }
                }
            }
            if (uploadType == "upload-video") {
                val mId = moduleIdInput.trim().toIntOrNull()?.coerceAtLeast(1) ?: 1
                val mName = moduleNameInput.trim().ifBlank { "默认模块" }
                api.uploadVideo(
                    auth = auth,
                    courseId = course.id.toString().toRequestBody(),
                    moduleId = mId.toString().toRequestBody(),
                    moduleName = mName.toRequestBody(),
                    title = name.toRequestBody(),
                    file = MultipartBody.Part.createFormData("file", "video.mp4", fileBody)
                )
            } else {
                api.uploadMaterial(
                    auth = auth,
                    courseId = course.id.toString().toRequestBody(),
                    title = name.toRequestBody(),
                    file = MultipartBody.Part.createFormData("file", name.ifBlank { "material" }, fileBody)
                )
            }
            open(course)
            message = "上传完成"
        }
    }

    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val id = materialId
        if (uri != null && id != null) run {
            val body = api.download(auth, id)
            withContext(Dispatchers.IO) {
                body.use { response ->
                    val output = context.contentResolver.openOutputStream(uri) ?: error("无法写入文件")
                    output.use { target -> response.byteStream().use { it.copyTo(target) } }
                }
            }
            message = "资料已保存到本地"
        }
    }

    LaunchedEffect(Unit) {
        run { loadPublicCourses() }
    }

    LaunchedEffect(auth) {
        if (auth.isNotBlank()) {
            run { refresh() }
        }
    }

    confirmCourse?.let { course ->
        AlertDialog(
            onDismissRequest = { confirmCourse = null },
            title = { Text("下架课程") },
            text = { Text("确定下架「${course.title}」？学生将无法再访问该课程。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmCourse = null
                    run {
                        api.removeCourse(auth, course.id)
                        selected = null
                        courses = courses.filterNot { it.id == course.id }
                        message = "课程已下架"
                    }
                }) { Text("确认下架") }
            },
            dismissButton = { TextButton(onClick = { confirmCourse = null }) { Text("取消") } }
        )
    }

    confirmVideo?.let { lesson ->
        AlertDialog(
            onDismissRequest = { confirmVideo = null },
            title = { Text("删除视频") },
            text = { Text("删除「${lesson.title}」的视频后，该课时会从目录移除。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmVideo = null
                    run {
                        api.remove(auth, lesson.id)
                        removedVideo = lesson.id
                        selected?.let { open(it) }
                        message = "视频已删除"
                    }
                }) { Text("确认删除") }
            },
            dismissButton = { TextButton(onClick = { confirmVideo = null }) { Text("取消") } }
        )
    }

    if (studying && selected != null) {
        Column(modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { studying = false }) { Text("← 返回课程详情") }
                Spacer(Modifier.weight(1f))
                Text(selected!!.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            }
            if (message.isNotBlank()) {
                Text(message, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall)
            }
            CourseStudyScreen(
                auth = auth,
                course = checkNotNull(selected),
                modifier = Modifier.weight(1f),
                removedVideo = removedVideo,
                onDeleteVideo = if (admin) ({ confirmVideo = it }) else null
            )
        }
        return
    }

    ScrollablePage(
        modifier = modifier.fillMaxSize().background(Color(0xFFF6F8FA)).imePadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 顶部品牌 + 账号状态栏（参照 MOOC 顶栏布局）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "智慧慕课 MOOC",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF00A86B)
                )
                Text(
                    text = if (session == null) "游客浏览中 · 登录后可购买/订阅与看课"
                    else "${if (admin) "管理员" else "学生"}：$currentUser",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (session == null) {
                Button(
                    onClick = { showAuthCard = !showAuthCard },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A86B)),
                    shape = RoundedCornerShape(20.dp)
                ) { Text(if (showAuthCard) "收起登录" else "登录 / 注册") }
            } else {
                OutlinedButton(
                    onClick = {
                        session = null
                        showAuthCard = false
                        students = null
                        selected = null
                        enrolledMap = emptyMap()
                        lessons = emptyList()
                        materials = emptyList()
                        onlyMyCourses = false
                        message = "已退出登录"
                    },
                    shape = RoundedCornerShape(20.dp)
                ) { Text("退出") }
            }
        }

        // 搜索框
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("搜索课程名称、类别或关键词…") },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(24.dp))
        )

        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (message.isNotBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(message, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }

        // 登录 / 注册面板
        if (session == null && showAuthCard) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("账号登录 / 学生注册", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("用户名（3~80字符）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("密码（8~128字符）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A86B)),
                            onClick = {
                                run {
                                    val res = api.authenticate("login", mapOf("username" to username, "password" to password)).data
                                    session = res
                                    password = ""
                                    showAuthCard = false
                                    refresh()
                                    selected?.let { open(it) }
                                    message = "登录成功"
                                }
                            }
                        ) { Text("登录") }
                        OutlinedButton(
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                run {
                                    val res = api.authenticate("register", mapOf("username" to username, "password" to password)).data
                                    session = res
                                    password = ""
                                    showAuthCard = false
                                    refresh()
                                    selected?.let { open(it) }
                                    message = "学生账号注册并登录成功"
                                }
                            }
                        ) { Text("注册学生") }
                    }
                }
            }
        }

        val course = selected
        if (course == null) {
            // 顶部快捷导航条
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !onlyMyCourses,
                    onClick = { onlyMyCourses = false },
                    label = { Text("全部课程 (${courses.size})") }
                )
                if (session != null && !admin) {
                    FilterChip(
                        selected = onlyMyCourses,
                        onClick = { onlyMyCourses = true },
                        label = { Text("我的课程 (${enrolledMap.size})") }
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = { run { refresh() } },
                    label = { Text("刷新") }
                )
            }

            // 管理员学生统计卡片
            if (admin && students != null) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("平台学生总数：${students?.get("total")?.asInt ?: 0}", fontWeight = FontWeight.Bold)
                        students?.getAsJsonArray("students")?.forEach { element ->
                            val student = element.asJsonObject
                            Text("${student.get("username").asString}：", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            student.getAsJsonArray("courses").forEach { item ->
                                val row = item.asJsonObject
                                val modeText = if (row.get("mode").asString == "PURCHASE") "已购买" else "已订阅"
                                Text(
                                    "  • ${row.get("title").asString}（$modeText · 已完成 ${row.get("completed_lessons").asInt} 节）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 左侧分类栏 + 右侧 Banner 卡片（参照 MOOC 首屏布局）
            val categories = remember(courses) {
                listOf("全部") + courses.map { it.category }.distinct()
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(210.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 左侧分类导航
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.width(118.dp).fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        categories.forEach { cat ->
                            val active = selectedCategory == cat
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) Color(0xFFE6F7F0) else Color.Transparent)
                                    .clickable { selectedCategory = cat }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = cat,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    color = if (active) Color(0xFF00A86B) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // 右侧 Banner 占位图卡片
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF00B87C), Color(0xFF0088CC))
                            )
                        )
                        .clickable {
                            courses.firstOrNull()?.let { run { open(it) } }
                        }
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.CenterStart),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = Color.White.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                "精选课程 · 随时学习",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            "系统化课程与实战资料",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "支持购买或订阅加入，在线观看视频并下载配套资料",
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2
                        )
                    }
                }
            }

            // 筛选后的课程列表
            val filtered = remember(courses, selectedCategory, searchQuery, onlyMyCourses, enrolledMap) {
                courses.filter { c ->
                    val catOk = selectedCategory == "全部" || c.category == selectedCategory
                    val q = searchQuery.trim()
                    val searchOk = q.isEmpty() || c.title.contains(q, true) ||
                            c.category.contains(q, true) || (c.description?.contains(q, true) == true)
                    val mineOk = !onlyMyCourses || (c.id in enrolledMap)
                    catOk && searchOk && mineOk
                }
            }

            Text(
                text = if (onlyMyCourses) "我的课程（${filtered.size}）" else "编辑推荐 · 全部课程（${filtered.size}）",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // 双列封面卡片网格（参照 MOOC“编辑推荐”卡片排布，封面用渐变占位图）
            val palette = listOf(
                listOf(Color(0xFF2B5876), Color(0xFF4E4376)),
                listOf(Color(0xFF11998E), Color(0xFF38EF7D)),
                listOf(Color(0xFF3A7BD5), Color(0xFF00D2FF)),
                listOf(Color(0xFF6A11CB), Color(0xFF2575FC)),
                listOf(Color(0xFF1F4037), Color(0xFF99F2C8))
            )

            filtered.chunked(2).forEachIndexed { rowIdx, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEachIndexed { colIdx, item ->
                        val mode = enrolledMap[item.id]
                        val grad = palette[(rowIdx * 2 + colIdx) % palette.size]
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = !busy) { run { open(item) } }
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                // 课程封面占位图
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(84.dp)
                                        .background(Brush.horizontalGradient(grad))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = item.category,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                    Text(
                                        text = item.title,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.align(Alignment.BottomStart)
                                    )
                                }
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.description.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = when (mode) {
                                                "PURCHASE" -> "已购买"
                                                "SUBSCRIBE" -> "已订阅"
                                                else -> if (item.price == 0.0) "免费" else "¥${item.price}"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (mode != null || item.price == 0.0) Color(0xFF00A86B) else Color(0xFFE65100)
                                        )
                                        Text(
                                            text = "查看详情 >",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            // 课程详情页
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = !busy, onClick = {
                    selected = null
                    lessons = emptyList()
                    materials = emptyList()
                }) { Text("← 返回课程列表") }
            }

            val joinedMode = enrolledMap[course.id]
            val canAccessContent = admin || (session != null && joinedMode != null)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF00A86B), Color(0xFF0077B6))))
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "${course.category} · ${if (course.price == 0.0) "免费课程" else "¥${course.price}"}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.align(Alignment.TopStart)
                        )
                        Text(
                            text = course.title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.BottomStart)
                        )
                    }

                    course.description?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    if (admin) {
                        TextButton(enabled = !busy, onClick = { confirmCourse = course }) {
                            Text("下架该课程", color = MaterialTheme.colorScheme.error)
                        }
                    }

                    if (!canAccessContent) {
                        HorizontalDivider()
                        Text(
                            text = if (session == null) "请先登录后再购买或订阅本课程"
                            else "当前尚未加入该课程，购买或订阅后即可查看学习资料与在线观看视频",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                enabled = !busy,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A86B)),
                                onClick = {
                                    run {
                                        if (session == null) {
                                            showAuthCard = true
                                            message = "请先登录学生账号"
                                            return@run
                                        }
                                        api.enroll(auth, course.id, mapOf("mode" to "PURCHASE"))
                                        refresh()
                                        open(course)
                                        message = "购买成功，已记录到你的课程库"
                                    }
                                }
                            ) { Text("购买课程") }

                            OutlinedButton(
                                enabled = !busy,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    run {
                                        if (session == null) {
                                            showAuthCard = true
                                            message = "请先登录学生账号"
                                            return@run
                                        }
                                        api.enroll(auth, course.id, mapOf("mode" to "SUBSCRIBE"))
                                        refresh()
                                        open(course)
                                        message = "订阅成功，已记录到你的课程库"
                                    }
                                }
                            ) { Text("订阅课程") }
                        }
                    } else {
                        if (!admin && joinedMode != null) {
                            Surface(
                                color = Color(0xFFE6F7F0),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "课程状态：${if (joinedMode == "PURCHASE") "已购买" else "已订阅"}",
                                    color = Color(0xFF00A86B),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Button(
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A86B)),
                            onClick = { removedVideo = null; studying = true }
                        ) { Text("在线观看课程视频") }
                    }
                }
            }

            if (canAccessContent) {
                // 学习资料区
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("学习资料", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (materials.isEmpty()) {
                            Text("暂无学习资料", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            materials.forEach { item ->
                                OutlinedButton(
                                    enabled = !busy,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        materialId = item.get("id").asLong
                                        saveFile.launch(item.get("title").asString)
                                    }
                                ) { Text("下载资料：${item.get("title").asString}") }
                            }
                        }
                    }
                }

                // 模块讨论区
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("课程讨论区", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        val distinctModules = lessons.distinctBy { it.module_id }
                        if (distinctModules.isEmpty()) {
                            Text("当前暂无已发布视频的讨论模块", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                distinctModules.forEach { lesson ->
                                    FilterChip(
                                        selected = module == lesson.module_id,
                                        onClick = {
                                            run {
                                                posts = api.discussion(auth, course.id, lesson.module_id).data
                                                    ?.map { it.asJsonObject }.orEmpty()
                                                module = lesson.module_id
                                                replyTo = null
                                                discussionText = ""
                                            }
                                        },
                                        label = { Text(lesson.module_name) }
                                    )
                                }
                            }
                        }

                        module?.let { moduleId ->
                            val threads = posts.groupBy { it.get("parent_id")?.takeUnless { id -> id.isJsonNull }?.asLong }
                            threads[null].orEmpty().forEach { post ->
                                val id = post.get("id").asLong
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFFF6F8FA), RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("${post.get("username").asString}：${post.get("body").asString}", style = MaterialTheme.typography.bodyMedium)
                                    TextButton(enabled = !busy, contentPadding = PaddingValues(0.dp), onClick = { replyTo = id }) {
                                        Text("回复", style = MaterialTheme.typography.labelSmall)
                                    }
                                    threads[id].orEmpty().forEach { reply ->
                                        Text(
                                            "↳ ${reply.get("username").asString}：${reply.get("body").asString}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 12.dp)
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = discussionText,
                                onValueChange = { discussionText = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(if (replyTo == null) "发表讨论或提问" else "回复问题") }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = !busy && discussionText.isNotBlank(),
                                    onClick = {
                                        run {
                                            val input = mutableMapOf<String, Any>("body" to discussionText)
                                            replyTo?.let { input["parentId"] = it }
                                            api.post(auth, course.id, moduleId, input)
                                            posts = api.discussion(auth, course.id, moduleId).data?.map { it.asJsonObject }.orEmpty()
                                            discussionText = ""
                                            replyTo = null
                                        }
                                    }
                                ) { Text("发布") }
                                if (replyTo != null) {
                                    TextButton(onClick = { replyTo = null }) { Text("取消回复") }
                                }
                            }
                        }
                    }
                }
            }

            // 管理员本地上传视频/资料与课时管理
            if (admin) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("管理员内容管理（本地上传）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("文件标题或课时新标题") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = moduleIdInput,
                                onValueChange = { moduleIdInput = it },
                                label = { Text("模块编号") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = moduleNameInput,
                                onValueChange = { moduleNameInput = it },
                                label = { Text("模块名称") },
                                singleLine = true,
                                modifier = Modifier.weight(2f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                enabled = !busy && title.isNotBlank(),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    uploadType = "upload-video"
                                    pickFile.launch("video/mp4")
                                }
                            ) { Text("上传 MP4 视频") }
                            OutlinedButton(
                                enabled = !busy && title.isNotBlank(),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    uploadType = "materials"
                                    pickFile.launch("*/*")
                                }
                            ) { Text("上传学习资料") }
                        }

                        lessons.forEach { lesson ->
                            HorizontalDivider()
                            Text("${lesson.module_name} · ${lesson.title}", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(enabled = !busy && title.isNotBlank(), onClick = {
                                    run {
                                        api.rename(auth, lesson.id, mapOf("title" to title))
                                        open(course)
                                        message = "课时标题已更新"
                                    }
                                }) { Text("改标题") }
                                TextButton(enabled = !busy && lesson.video_url.isNotBlank(), onClick = {
                                    confirmVideo = lesson
                                }) { Text("删视频", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
    }
}