@echo off
chcp 936 >nul
rem 构建 HorizonAdminMonitor。
rem 编译期依赖放在 libs，三者都只在编译期使用，不打入产物：
rem   bukkit-api-1.7.10.jar  取自 Thermos 服务端 jar 的 org/bukkit
rem   bungee-chat.jar        取自 Thermos 服务端 jar 的 net/md_5/bungee/api，用于可点击聊天按钮
rem   protocollib-3.7.jar   取自测试服 plugins 目录

setlocal
set HERE=%~dp0
cd /d "%HERE%"

set VERSION=1.1.0
set API_JAR=%HERE%libs\bukkit-api-1.7.10.jar
set BUNGEE_JAR=%HERE%libs\bungee-chat.jar
set PLIB_JAR=%HERE%libs\protocollib-3.7.jar

if not exist "%API_JAR%" call :fetch_api
if not exist "%BUNGEE_JAR%" call :fetch_api
if not exist "%PLIB_JAR%" (
    echo [错误] 缺少 libs\protocollib-3.7.jar
    echo        从测试服 plugins 目录复制 ProtocolLib.jar 并改名为 protocollib-3.7.jar
    goto fail
)

echo [构建] mvn clean package
call mvn -B clean package
if errorlevel 1 goto fail

rem 发行包：GitHub Release 上传的就是 release 目录下这一份
set OUT_JAR=%HERE%target\HorizonAdminMonitor-%VERSION%.jar
if not exist "%OUT_JAR%" (
    echo [错误] 未找到产物 %OUT_JAR%
    goto fail
)
if not exist "%HERE%release" mkdir "%HERE%release"
copy /y "%OUT_JAR%" "%HERE%release\HorizonAdminMonitor-%VERSION%.jar" >nul
if errorlevel 1 (
    echo [错误] 复制发行包失败
    goto fail
)

echo.
echo 构建完成：%OUT_JAR%
echo 发行包：%HERE%release\HorizonAdminMonitor-%VERSION%.jar
echo 安装位置：服务端 plugins 目录，重启服务端后生效
goto end

:fetch_api
set URL=https://github.com/GTNewHorizons/Thermos/releases/download/1.0-GTNH/Thermos-1.7.10-1614.UNOFFICIAL-server.jar
set EXPECTED=b02e4c9d6cd2df87aac34f314c35fb1d5995e72c
set JAR_TOOL=jar
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\jar.exe" set JAR_TOOL=%JAVA_HOME%\bin\jar.exe

echo [依赖] 提取 Bukkit API 与聊天组件
if exist "%HERE%tmp\api" rmdir /s /q "%HERE%tmp\api"
mkdir "%HERE%tmp\api"
if not exist "%HERE%libs" mkdir "%HERE%libs"

curl -L --fail --max-time 300 -o "%HERE%tmp\thermos-server.jar" "%URL%"
if errorlevel 1 (
    echo [错误] 下载失败，请手工放置 libs\bukkit-api-1.7.10.jar 与 libs\bungee-chat.jar
    goto fail
)

set ACTUAL=
for /f "skip=1 delims=" %%H in ('certutil -hashfile "%HERE%tmp\thermos-server.jar" SHA1') do if not defined ACTUAL set "ACTUAL=%%H"
set ACTUAL=%ACTUAL: =%
if /i not "%ACTUAL%"=="%EXPECTED%" (
    echo [错误] SHA-1 校验不匹配，请手工放置 libs\bukkit-api-1.7.10.jar 与 libs\bungee-chat.jar
    goto fail
)

pushd "%HERE%tmp\api"
"%JAR_TOOL%" xf "%HERE%tmp\thermos-server.jar" org/bukkit net/md_5/bungee/api
"%JAR_TOOL%" cf "%API_JAR%" org
if exist net "%JAR_TOOL%" cf "%BUNGEE_JAR%" net
popd
if exist "%HERE%tmp\api" rmdir /s /q "%HERE%tmp\api"
del /q "%HERE%tmp\thermos-server.jar" 2>nul
exit /b 0

:fail
echo.
echo [失败] 构建未完成

:end
endlocal
pause
