#!/bin/sh
# Нужны JDK 21 и в libs/: paper-api 1.21.x с зависимостями и VaultAPI (плюс NymbusEvent-5_2.jar, он уже там)
set -e
rm -rf out && mkdir out
unzip -oq libs/NymbusEvent-5_2.jar -d out -x 'META-INF/*'
javac -encoding UTF-8 --release 21 -cp "out:$(ls libs/*.jar | tr '\n' ':')" -d out $(find src/main/java -name '*.java')
cp src/main/resources/* out/
jar cf NymbusEvent-5_3.jar -C out .
echo "Готово: NymbusEvent-5_3.jar"
