@echo off
chcp 65001 >nul
title 轻伴 - 启动模拟器
echo ============================================
echo  正在启动 Android 模拟器（lightcp36 / API 36）
echo  首次启动约 30-60 秒，请耐心等待手机画面出现
echo  注意：关闭本窗口 = 关闭模拟器
echo ============================================
"E:\Android\emulator\emulator.exe" -avd lightcp36
