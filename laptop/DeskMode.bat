@echo off
rem Double-click to start DeskMode on Windows.
python "%~dp0deskmode.py" %*
if errorlevel 1 pause
