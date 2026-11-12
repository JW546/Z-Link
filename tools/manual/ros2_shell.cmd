@echo off
rem Open a PowerShell window with the project ROS 2 environment loaded.
cd /d "%~dp0..\.."
powershell -NoProfile -ExecutionPolicy Bypass -NoExit -Command ". '.\tools\setup_ros2_humble_env.ps1'"
