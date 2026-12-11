#!/usr/bin/env bash
# Compila o checkBusca-Poi-Edi e gera dist/checkBusca-Poi-Edi.jar
#   ./build.sh test   -> roda testes das regras e compila o plugin
#   ./build.sh        -> idem
# Variáveis:
#   JOSM_JAR=/caminho/josm.jar   usa um JAR local do JOSM em vez de baixar
#   JAVA_RELEASE=17              nível de bytecode (padrão 17; use 21 se preferir)
set -euo pipefail
cd "$(dirname "$0")"

VERSION="${VERSION:-1.0}"
MAINVERSION="19678"
RELEASE="${JAVA_RELEASE:-17}"
PKG="org/openstreetmap/josm/plugins/checkbusca"
JOSM_JAR="${JOSM_JAR:-lib/josm-tested.jar}"

rm -rf build dist
mkdir -p build/test build/classes dist lib

echo "==> Testando regras de nomes (sem JOSM)"
PURE="NameRules NameCepRules Numerals TypoRules CepRules CnefeLink AbbrevSet StatusStore AddrKind AddrVerdict AddrRules OverpassSearch"
PURE_SRC=""
for c in $PURE; do PURE_SRC="$PURE_SRC src/main/java/$PKG/$c.java"; done
javac --release "$RELEASE" -encoding UTF-8 -d build/test $PURE_SRC \
  "src/test/java/$PKG/AddrRulesTest.java"
java -cp build/test org.openstreetmap.josm.plugins.checkbusca.AddrRulesTest

if [ ! -f "$JOSM_JAR" ]; then
  echo "==> Baixando JOSM (referência de compilação) para $JOSM_JAR"
  curl -fL -o "$JOSM_JAR" "https://josm.openstreetmap.de/josm-tested.jar"
fi

echo "==> Compilando plugin contra $JOSM_JAR"
javac --release "$RELEASE" -encoding UTF-8 -Xlint:all -cp "$JOSM_JAR" -d build/classes \
  src/main/java/$PKG/*.java

cat > build/MANIFEST.MF <<EOF
Manifest-Version: 1.0
Plugin-Class: org.openstreetmap.josm.plugins.checkbusca.CheckBuscaPlugin
Plugin-Description: checkBusca-Poi-Edi - QA de endereços (addr:*), telefones, sites e nomes de POIs e edificações do Brasil via Overpass.
Plugin-Version: $VERSION
Plugin-Mainversion: $MAINVERSION
Plugin-Date: $(date +%Y-%m-%d)
Plugin-Link: https://github.com/mapaslivre/CkeckBusca-POI-EDI
Author: Raphael de Assis (raphaelmirc) <raphael@umbraosm.com.br>
Plugin-Early: false
EOF

cp LICENSE build/classes/
jar cfm dist/checkBusca-Poi-Edi.jar build/MANIFEST.MF -C build/classes .
echo "==> Pronto: dist/checkBusca-Poi-Edi.jar"
