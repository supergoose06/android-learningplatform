# android-learningplatform
安卓学习平台，包含 Android 前端 + 后端服务

## 目录结构
- `and/`：Android 前端项目
- `and-backend/`：后端服务

## 环境说明

### 前端 and
Android Studio 打开 `and` 文件夹，同步 Gradle，编译运行。

### 后端 and-backend
打开powershell，依次输入
Set-Location E:\and-backend（根据自己的项目地址来）
\gradlew.bat bootRun（打开后端）
打开and里面的小手机
然后开一个新powershell 输入& 'C:\Users\10194\AppData\Local\Android\Sdk\platform-tools\adb.exe' reverse tcp:8001 tcp:8001

## 运行步骤
1. 启动后端服务
2. Android Studio 点开绿色小按钮运行前端 APP


