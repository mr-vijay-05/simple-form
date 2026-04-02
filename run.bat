@echo off
echo 🎓 Starting Student Management System...
echo.
echo Compiling Java application...
javac -cp "lib/*" StudentServer.java

if errorlevel 1 (
    echo ❌ Compilation failed!
    pause
    exit /b 1
)

echo ✅ Compilation successful!
echo 🚀 Starting server...
echo.
java -cp "lib/*;." --enable-native-access=ALL-UNNAMED StudentServer