@echo off
title Basic CDR Analyzer Pro v2.0.0 - Laptop Edition
set "APP_FILE=%~dp0BasicCDRAnalyzerPro-Laptop.html"

where msedge >nul 2>nul
if %errorlevel%==0 (
  start "" msedge --app="file:///%APP_FILE:\=/%" --start-maximized
  exit /b 0
)

where chrome >nul 2>nul
if %errorlevel%==0 (
  start "" chrome --app="file:///%APP_FILE:\=/%" --start-maximized
  exit /b 0
)

start "" "%APP_FILE%"
