@echo off
chcp 65001 >nul
title 轻伴 - 启动后端服务
cd /d E:\LightCompan-Preview
echo ============================================
echo  正在启动轻伴后端（Spring Boot，端口 8080）
echo  关闭本窗口 = 停止后端
echo ============================================
set /p pw=请输入本机 MySQL root 密码后回车: 
java "-DMYSQL_PASSWORD=%pw%" -jar target\lightcompanion-system-0.0.1-SNAPSHOT.jar
