@echo off
"%~dp0runtime\bin\java.exe" -XX:+UseSerialGC -XX:+AutoCreateSharedArchive "-XX:SharedArchiveFile=%~dp0runtime\english.jsa" -Xlog:disable -jar "%~dp0english.jar" %*
