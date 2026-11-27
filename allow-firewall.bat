@echo off
chcp 65001 >nul
title Tickwire - firewall

net session >nul 2>&1
if errorlevel 1 (
  echo.
  echo   Administrator rights are required.
  echo   Right-click the file and choose "Run as administrator".
  echo.
  pause
  exit /b 1
)

echo   Opening ports for Tickwire...

rem remove rules from older versions of this script
netsh advfirewall firewall delete rule name="Tickwire TCP" >nul 2>&1
netsh advfirewall firewall delete rule name="Tickwire UDP" >nul 2>&1
netsh advfirewall firewall delete rule name="Tickwire UDP in" >nul 2>&1
netsh advfirewall firewall delete rule name="Tickwire UDP out" >nul 2>&1

rem game traffic: snake 45800, chess 45801 - both servers use UDP, TCP is open too for tools
for %%P in (45800 45801) do (
  netsh advfirewall firewall delete rule name="Tickwire UDP %%P" >nul 2>&1
  netsh advfirewall firewall delete rule name="Tickwire TCP %%P" >nul 2>&1
  netsh advfirewall firewall add rule name="Tickwire UDP %%P" dir=in action=allow protocol=UDP localport=%%P >nul
  netsh advfirewall firewall add rule name="Tickwire TCP %%P" dir=in action=allow protocol=TCP localport=%%P >nul
  echo   open: %%P/UDP and %%P/TCP
)

rem LAN discovery broadcasts
netsh advfirewall firewall delete rule name="Tickwire discovery in" >nul 2>&1
netsh advfirewall firewall delete rule name="Tickwire discovery out" >nul 2>&1
netsh advfirewall firewall add rule name="Tickwire discovery in" dir=in action=allow protocol=UDP localport=45777 >nul
netsh advfirewall firewall add rule name="Tickwire discovery out" dir=out action=allow protocol=UDP localport=45777 >nul
echo   open: 45777/UDP (LAN discovery, in and out)

echo.
echo   Done: incoming traffic is allowed on 45800 (snake) and 45801 (chess).
echo   If a game uses another port, open it the same way, or simply press
echo   "Allow" in the Windows firewall dialog.
echo.
pause
