# checkBusca-Poi-Edi — QA de endereços, POIs e edificações do Brasil (JOSM)

**Versão 1.0** · Lançado em 11/12/2026 · Java 17+ · JOSM 19678+ · Licença GPL v2 ou posterior

Plugin do [JOSM](https://josm.openstreetmap.de/) que procura, por estado, município ou bairro (via Overpass, sem baixar dados antes), objetos (nós, vias e relações) com problemas de padrão em **endereço (`addr:*`), telefone, site e nome** de POIs e edificações do Brasil, e ajuda a corrigi-los no JOSM com revisão antes de aplicar.

É irmão do [ViaCheck-Busca](https://github.com/mapaslivre/Viacheck-busca), que faz o mesmo para nomes de vias.

---

## Capturas de tela

**Menu Ferramentas → checkBusca-Poi-Edi**

![Menu Ferramentas](docs/menu-ferramentas.png)

**Janela de busca**, com a lista de resultados, as sugestões de correção e o botão **Sobre**

![Resultados da busca](docs/resultados-busca.png)

**Janela Sobre**, com os dados do plugin, a licença e o contato

![Janela Sobre](docs/janela-sobre.png)

---

## Instalar

### Pela lista de plugins do JOSM
1. **Editar → Preferências → Plugins**
2. Procure **checkBusca-Poi-Edi**, marque e clique em **OK**
3. Reinicie o JOSM

### Manualmente
1. Baixe o **`checkBusca-Poi-Edi.jar`** na página de **[Releases](https://github.com/mapaslivre/CkeckBusca-POI-EDI/releases/latest)**.
   - Link direto (sempre a última versão): <https://github.com/mapaslivre/CkeckBusca-POI-EDI/releases/latest/download/checkBusca-Poi-Edi.jar>
   - Versão 1.0: <https://github.com/mapaslivre/CkeckBusca-POI-EDI/releases/download/v1.0/checkBusca-Poi-Edi.jar>
2. Copie para a pasta de plugins do JOSM:

| Sistema | Pasta |
|---|---|
| Linux | `~/.local/share/JOSM/plugins/` |
| Windows | `%APPDATA%\JOSM\plugins\` |
| macOS | `~/Library/JOSM/plugins/` |

3. Em **Preferências → Plugins**, marque **checkBusca-Poi-Edi** e reinicie o JOSM.

---

## Verificações

| Consulta | Detecta | Sugestão |
|---|---|---|
| CEP | `50030220`, `50.030-220`, `50030 220`, `CEP 50030-220`, `1.310.100` (7 dígitos), texto | `50030-220`; 7 dígitos ganham `0` na frente (`01310-100`, confira) |
| addr:street abreviado | `R. José`, `Av.`, `Dr.`… | forma por extenso |
| addr:street maiúsculas | `AV. BRASIL` | `Avenida Brasil` |
| addr:street erro de digitação | `Sao Jose`, `Avnida`, `Dotor`… | corrigido |
| addr:street com número | `Rua 10`, `Rua 15 de Novembro` | `Rua Dez`, `Rua Quinze de Novembro` |
| Número fora do padrão | `s/n`, `S/N`, `sn`, `s.n.`, `sem número` (qualquer forma de "sem número") · `nº 123` · `12, 14` · texto | **remove `addr:housenumber` e adiciona `nohousenumber=yes`** · `123` · `12;14` · (texto: sem sugestão) |
| Telefone | `(81) 99999-1234`, `81 3333-4444`, `+5581…`, `081…` | `+55 81 99999-1234` / `+55 81 3333-4444`; sem DDD ou 8 dígitos de celular: sem sugestão. 0800 e similares são ignorados |
| Site | `www.loja.com.br`, `loja.com.br/contato` | `https://…` (confira) |
| addr:city / addr:state | `RECIFE` · `Pernambuco`, `pe` | `Recife` · `PE` |
| Nome de POI em maiúsculas | `BANCO DO BRASIL` (2+ palavras; siglas de uma palavra ficam) | `Banco do Brasil` (revise siglas) |
| Espaços sobrando | espaço no início/fim ou duplo em `name`, `addr:street`, `addr:housenumber`, `addr:city` | corrigido |
| Número sem rua | `addr:housenumber` sem `addr:street` nem `addr:place` (desligada por padrão) | nenhuma |

Tags de telefone: `phone`, `contact:phone`, `mobile`, `contact:mobile`; de site: `website`, `contact:website`.

## Como usar

O plugin adiciona o item **Ferramentas → checkBusca-Poi-Edi** (atalho Alt+Ctrl+Shift+C). Os dados do plugin, a licença e o contato ficam no botão **Sobre**, ao lado de **BUSCAR** e **Cancelar**.

1. Escolha o **estado** e, se quiser, o **município** e o **bairro** (nome exato, com limite administrativo nível 9/10 no OSM).
2. Marque as consultas e clique em **BUSCAR**. Com município, a opção *Dividir por bairros (ou partes)* deixa cada consulta mais leve.
3. Filtre por tipo, status e texto; veja os contadores.
4. **Corrigir:** selecione linhas (use **Selecionar todos os resultados** ou Ctrl+A depois de filtrar por um tipo) e clique em **Aplicar correção (selecionadas)**.
   **Nada é corrigido automaticamente.** O plugin baixa os objetos, seleciona no mapa e abre a janela **Revisar correções**: uma tabela com objeto, tag, valor atual, novo valor (editável) e a tag extra que será gravada. Clicar numa linha seleciona e dá zoom no objeto. Marque o que quer aplicar e clique em **Aplicar marcados**: é uma única edição **desfazível (Ctrl+Z)**, e só depois você envia ao OSM. Valores que mudaram depois da busca não são sobrescritos.
5. Também: Abrir no JOSM / iD, **Ver no CNEFE (faces)**, Baixar selecionadas/todas, Copiar sugestão, Marcar corrigida / Ignorar / Reabrir (salvo em `plugins/checkbusca/status.properties`) e Exportar CSV.

Sem número: `addr:housenumber=s/n` é tratado como errado; a correção apaga `addr:housenumber` e grava `nohousenumber=yes`.

> ⚠️ Automatize só o que você conferiu. Faça os lotes por tipo e por município, e revise a amostra antes de enviar.

## Acompanhar a busca

Durante a busca aparece no topo da janela uma faixa azul com o estado, o município, a consulta em andamento (n de m), as consultas desta busca e uma barra de progresso;
a consulta rodando fica destacada em amarelo na lista. Ao terminar a faixa vira verde (concluída), âmbar (resultado parcial ou falhas) ou laranja (cancelada).

## Compilar

Requisitos: **JDK 17+** e o `josm.jar`.

```bash
chmod +x build.sh
JOSM_JAR=/opt/josm/josm.jar ./build.sh
```

O script roda os testes das regras e gera **`dist/checkBusca-Poi-Edi.jar`**. Para mudar a versão: `VERSION=1.1 JOSM_JAR=/opt/josm/josm.jar ./build.sh`.

---

## Novidades

### 1.0 (11/12/2026)
- Primeira versão publicada no GitHub, com código-fonte, README e licença GPL v2.
- Botão **Sobre** na janela de busca, com os dados do plugin, a licença e o contato.
- Verificações de CEP, `addr:street`, número, telefone, site, cidade/estado, nomes de POI em maiúsculas e espaços sobrando, com janela de revisão antes de aplicar.

---

## Licença

Este plugin é software livre, distribuído sob a **[GNU General Public License v2](LICENSE) ou posterior** (GPL-2.0-or-later), a mesma licença do JOSM.

Copyright © 2026 Raphael de Assis.

- **A GPL v2 permite** usar o plugin para qualquer finalidade, inclusive comercial, e estudar, modificar, copiar e distribuir o código.
- **A GPL v2 exige** que quem distribuir o plugin, original ou modificado, disponibilize também o código-fonte, mantenha a mesma licença e preserve os avisos de copyright. O software é fornecido sem garantia.
- **Dados do OpenStreetMap:** os dados consultados continuam sob a **[ODbL](https://opendatacommons.org/licenses/odbl/)**, © colaboradores do OpenStreetMap ([atribuição](https://www.openstreetmap.org/copyright)).

---

## Contribuir

Sugestões, erros e melhorias são bem-vindos pelas [Issues](https://github.com/mapaslivre/CkeckBusca-POI-EDI/issues).

---

## Desenvolvedor

- **Raphael de Assis** — <raphael@umbraosm.com.br>
- **ID OSM:** [raphaelmirc](https://www.openstreetmap.org/user/raphaelmirc)
- **Lançamento:** 11/12/2026 (versão 1.0)
- **Licença:** GPL v2 ou posterior (como o JOSM)
- [MapasLivre](https://github.com/mapaslivre) / UMBRAOSM
