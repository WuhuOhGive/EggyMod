@echo off
REM Build the bomber mod. Gradle 8.12 must be available locally (JDK 17 is set in gradle.properties).
set GRADLE="C:/Users/abc08/.gradle/wrapper/dists/gradle-8.12-bin/7vg77h8jomrdpgh5hmwhreghw/gradle-8.12/bin/gradle.bat"
call %GRADLE% build --offline %*
