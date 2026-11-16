@echo off
chcp 65001 >nul
title Snake NET - firewall

net session >nul 2>&1
if errorlevel 1 (
  echo.
  echo   Administrator rights are required.
  echo   Right-click the file and choose "Run as administrator".
  echo.
  pause
  exit /b 1
)

echo   Opening ports for Snake NET...

rem remove rules from older versions of this script
netsh advfirewall firewall delete rule name="Snake NET TCP" >nul 2>&1
netsh advfirewall firewall delete rule name="Snake NET UDP" >nul 2>&1
netsh advfirewall firewall delete rule name="Snake NET UDP in" >nul 2>&1
netsh advfirewall firewall delete rule name="Snake NET UDP out" >nul 2>&1

rem game traffic: snake 45800, chess 45801 - both servers use UDP, TCP is open too for tools
for %%P in (45800 45801) do (
  netsh advfirewall firewall delete rule name="Snake NET UDP %%P" >nul 2>&1
  netsh advfirewall firewall delete rule name="Snake NET TCP %%P" >nul 2>&1
  netsh advfirewall firewall add rule name="Snake NET UDP %%P" dir=in action=allow protocol=UDP localport=%%P >nul
  netsh advfirewall firewall add rule name="Snake NET TCP %%P" dir=in action=allow protocol=TCP localport=%%P >nul
  echo   open: %%P/UDP and %%P/TCP
)

rem LAN discovery broadcasts
netsh advfirewall firewall delete rule name="Snake NET discovery in" >nul 2>&1
netsh advfirewall firewall delete rule name="Snake NET discovery out" >nul 2>&1
netsh advfirewall firewall add rule name="Snake NET discovery in" dir=in action=allow protocol=UDP localport=45777 >nul
netsh advfirewall firewall add rule name="Snake NET discovery out" dir=out action=allow protocol=UDP localport=45777 >nul
echo   open: 45777/UDP (LAN discovery, in and out)

echo.
echo   Done: incoming traffic is allowed on 45800 (snake) and 45801 (chess).
echo   If a game uses another port, open it the same way, or simply press
echo   "Allow" in the Windows firewall dialog.
echo.
pause
