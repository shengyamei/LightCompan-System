@echo off
chcp 65001 >nul
title 轻伴 - 打开 App
echo 正在唤起模拟器里的「轻伴」App…
"E:\Android\platform-tools\adb.exe" shell am start -n org.csu.lightcompanion.app/.MainActivity
echo.
echo 已发送启动指令，请查看模拟器窗口。
timeout /t 3 >nul
