#include <jni.h>
#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <sstream>
#include <string>
#include <vector>

namespace {

// RAII en C++: adquiere la cadena UTF-8 desde la JVM al construir el objeto
// y garantiza ReleaseStringUTFChars en el destructor aunque haya retornos anticipados.
struct JniUtf8Guard {
    JNIEnv* env;
    jstring jstr;
    const char* chars;

    JniUtf8Guard(JNIEnv* e, jstring s) : env(e), jstr(s), chars(nullptr) {
        if (s != nullptr) {
            chars = env->GetStringUTFChars(s, nullptr);
        }
    }

    ~JniUtf8Guard() {
        if (jstr != nullptr && chars != nullptr) {
            env->ReleaseStringUTFChars(jstr, chars);
        }
    }

    std::string str() const {
        return chars != nullptr ? std::string(chars) : std::string();
    }
};

// Atributo individual de un nodo SVG conservando el nombre original (por ejemplo stroke-width o viewBox).
struct SvgNodeAttr {
    std::string name;
    std::string value;
};

struct SvgNode {
    int index;
    int parentIndex;
    std::string tag;
    std::string id;
    int startLine;
    int endLine;
    int depth;
    bool hidden;
    bool selfClosing;
    bool multilineTag;
    int startOffset;         // Índice UTF-16 de '<' de apertura
    int endOffset;           // Índice UTF-16 justo tras '/>' o '</tag>'
    int openTagEndOffset;    // Índice UTF-16 justo tras '>' o '/>' de la etiqueta de apertura
    int closeTagStartOffset; // Índice UTF-16 de '<' en '</tag>', o -1 si es autocierre/sin cierre
    std::string textContent;
    std::vector<SvgNodeAttr> attrs;
};

struct FoldRegion {
    int startLine;
    int endLine;
    std::string label;
    std::string kind; // "region" | "tag"
};

struct OpenFrame {
    std::string name;
    int line;
    int col;
    size_t nodeIndex;
    size_t openTagEndByteIdx;
    bool hasChildElement;
};

struct RegionFrame {
    int startLine;
    std::string label;
};

struct ViewBoxData {
    double minX = 0.0;
    double minY = 0.0;
    double width = 32.0;
    double height = 32.0;
};

struct HexColorMatch {
    std::string raw;
    std::string normalized; // #RRGGBBAA en mayúsculas
    int startOffset;        // Índice UTF-16 compatible con String de Kotlin/Java
    int endOffset;
    int line;
    bool hasAlpha;
};

std::string toLowerAscii(std::string s) {
    for (char& c : s) {
        c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    }
    return s;
}

// Restringe el plegado por etiqueta a contenedores SVG reales para evitar pestañas
// innecesarias sobre figuras sueltas (<circle />, <rect />) o sobre la raíz <svg>.
bool isStructuralFoldTag(const std::string& lowerTag) {
    return lowerTag == "g" ||
           lowerTag == "defs" ||
           lowerTag == "symbol" ||
           lowerTag == "clippath" ||
           lowerTag == "mask" ||
           lowerTag == "pattern" ||
           lowerTag == "lineargradient" ||
           lowerTag == "radialgradient" ||
           lowerTag == "marker" ||
           lowerTag == "style" ||
           lowerTag == "switch" ||
           lowerTag == "a";
}

std::string trimAscii(const std::string& s) {
    size_t start = 0;
    while (start < s.size() && std::isspace(static_cast<unsigned char>(s[start]))) {
        ++start;
    }
    size_t end = s.size();
    while (end > start && std::isspace(static_cast<unsigned char>(s[end - 1]))) {
        --end;
    }
    return s.substr(start, end - start);
}

// Elimina comentarios <!-- ... --> antes de leer el texto interno de un nodo hoja (<text>, <title>).
std::string extractPlainTextWithoutComments(const std::string& inner) {
    std::string cleaned;
    cleaned.reserve(inner.size());
    size_t pos = 0;
    while (pos < inner.size()) {
        size_t cStart = inner.find("<!--", pos);
        if (cStart == std::string::npos) {
            cleaned.append(inner, pos, inner.size() - pos);
            break;
        }
        cleaned.append(inner, pos, cStart - pos);
        size_t cEnd = inner.find("-->", cStart + 4);
        if (cEnd == std::string::npos) break;
        pos = cEnd + 3;
    }
    return trimAscii(cleaned);
}

std::string escapeJson(const std::string& input) {
    std::string out;
    out.reserve(input.size() + 16);
    for (unsigned char c : input) {
        switch (c) {
            case '"': out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\b': out += "\\b"; break;
            case '\f': out += "\\f"; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default:
                if (c < 0x20) {
                    char buf[8];
                    std::snprintf(buf, sizeof(buf), "\\u%04x", c);
                    out += buf;
                } else {
                    out += static_cast<char>(c);
                }
                break;
        }
    }
    return out;
}

double parseLeadingNumber(const std::string& raw, bool* ok) {
    std::string cleaned;
    for (char c : raw) {
        if (std::isdigit(static_cast<unsigned char>(c)) || c == '.' || c == '-' || c == '+') {
            cleaned += c;
        } else if (!cleaned.empty()) {
            break;
        }
    }
    if (cleaned.empty()) {
        *ok = false;
        return 0.0;
    }
    char* endPtr = nullptr;
    double val = std::strtod(cleaned.c_str(), &endPtr);
    *ok = (endPtr != cleaned.c_str());
    return val;
}

ViewBoxData parseViewBoxAttrs(
    const std::string& vbAttr,
    const std::string& wAttr,
    const std::string& hAttr
) {
    ViewBoxData out;
    if (!vbAttr.empty()) {
        std::string normalized = vbAttr;
        for (char& c : normalized) {
            if (c == ',') c = ' ';
        }
        std::istringstream iss(normalized);
        double vals[4];
        int count = 0;
        while (count < 4 && (iss >> vals[count])) {
            ++count;
        }
        if (count == 4 && vals[2] > 0.0 && vals[3] > 0.0) {
            out.minX = vals[0];
            out.minY = vals[1];
            out.width = vals[2];
            out.height = vals[3];
            return out;
        }
    }

    bool okW = false;
    bool okH = false;
    double w = parseLeadingNumber(wAttr, &okW);
    double h = parseLeadingNumber(hAttr, &okH);
    if (okW && okH && w > 0.0 && h > 0.0) {
        out.minX = 0.0;
        out.minY = 0.0;
        out.width = w;
        out.height = h;
    }
    return out;
}

// Valida viewBox estricto en <svg>: exige exactamente 4 números finitos y ancho/alto positivos.
std::string validateViewBoxStrict(const std::string& vbAttr) {
    std::string trimmed = trimAscii(vbAttr);
    if (trimmed.empty()) {
        return "Atributo viewBox vacio (espera 4 numeros)";
    }
    std::string normalized = trimmed;
    for (char& c : normalized) {
        if (c == ',') c = ' ';
    }
    std::istringstream iss(normalized);
    std::string token;
    std::vector<double> vals;
    while (iss >> token) {
        char* endPtr = nullptr;
        double v = std::strtod(token.c_str(), &endPtr);
        if (endPtr == token.c_str() || *endPtr != '\0' || !std::isfinite(v)) {
            return "Valor no numerico en viewBox: '" + token + "'";
        }
        vals.push_back(v);
    }
    if (vals.size() != 4) {
        return "viewBox requiere 4 numeros (minX minY ancho alto)";
    }
    if (vals[2] <= 0.0 || vals[3] <= 0.0) {
        return "Ancho y alto de viewBox deben ser mayores que 0";
    }
    return "";
}

inline int utf16StepForByte(unsigned char ch) {
    if (ch < 0x80) return 1;
    if ((ch & 0xC0) == 0x80) return 0; // Byte de continuación UTF-8
    if ((ch & 0xF8) == 0xF0) return 2; // Plano suplementario UTF-16 (4 bytes UTF-8)
    return 1;                          // Secuencias de 2 o 3 bytes UTF-8
}

// Avanza el puntero UTF-8 actualizando línea, columna y desplazamiento UTF-16.
// En Java/Kotlin, los índices de String son unidades UTF-16: un carácter de 4 bytes
// en UTF-8 ocupa 2 unidades UTF-16 (par subrogado) y los bytes de continuación 0.
inline void advancePos(
    const std::string& xml,
    size_t& idx,
    int& line,
    int& col,
    int& utf16Pos
) {
    unsigned char ch = static_cast<unsigned char>(xml[idx]);
    if (ch == '\n') {
        ++line;
        col = 1;
    } else if ((ch & 0xC0) != 0x80) {
        ++col;
    }
    utf16Pos += utf16StepForByte(ch);
    ++idx;
}

inline bool isHexDigitAscii(char c) {
    return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
}

inline bool isIdentCharAscii(char c) {
    return isHexDigitAscii(c) ||
           (c >= 'g' && c <= 'z') ||
           (c >= 'G' && c <= 'Z') ||
           c == '_' || c == '-';
}

inline char toUpperHexChar(char c) {
    return (c >= 'a' && c <= 'f') ? static_cast<char>(c - 'a' + 'A') : c;
}

// Normaliza #RGB, #RRGGBB y #RRGGBBAA a #RRGGBBAA en mayúsculas.
std::string normalizeHexRgba(const std::string& raw) {
    if (raw.empty() || raw[0] != '#') return "";
    size_t digits = raw.size() - 1;
    std::string out;
    out.reserve(9);
    out += '#';
    if (digits == 3) {
        for (size_t k = 1; k <= 3; ++k) {
            char u = toUpperHexChar(raw[k]);
            out += u;
            out += u;
        }
        out += "FF";
        return out;
    }
    if (digits == 6) {
        for (size_t k = 1; k <= 6; ++k) out += toUpperHexChar(raw[k]);
        out += "FF";
        return out;
    }
    if (digits == 8) {
        for (size_t k = 1; k <= 8; ++k) out += toUpperHexChar(raw[k]);
        return out;
    }
    return "";
}

// Escanea códigos hexadecimales válidos en un único recorrido lineal O(n),
// omitiendo comentarios XML (para no confundir #region o notas con muestras de color)
// y referencias url(#id). Devuelve índices UTF-16 listos para Compose TextRange.
std::vector<HexColorMatch> scanHexColorsNative(const std::string& xml) {
    std::vector<HexColorMatch> matches;
    const size_t n = xml.size();
    size_t i = 0;
    int line = 1;
    int utf16Pos = 0;

    while (i < n) {
        unsigned char uch = static_cast<unsigned char>(xml[i]);

        // Salta comentarios XML manteniendo línea y desplazamiento UTF-16 sincronizados.
        if (uch == '<' && i + 3 < n && xml.compare(i, 4, "<!--") == 0) {
            size_t closePos = xml.find("-->", i + 4);
            size_t target = (closePos == std::string::npos) ? n : closePos + 3;
            while (i < target) {
                unsigned char c = static_cast<unsigned char>(xml[i]);
                if (c == '\n') ++line;
                utf16Pos += utf16StepForByte(c);
                ++i;
            }
            continue;
        }

        if (uch == '#') {
            bool prevOk = (i == 0) ||
                          (!std::isalnum(static_cast<unsigned char>(xml[i - 1])) && xml[i - 1] != '_');
            bool isUrlRef = (i >= 4) && toLowerAscii(xml.substr(i - 4, 4)) == "url(";

            if (prevOk && !isUrlRef) {
                size_t j = i + 1;
                while (j < n && isHexDigitAscii(xml[j]) && (j - (i + 1)) < 9) {
                    ++j;
                }
                size_t digitLen = j - (i + 1);
                bool nextOk = (j >= n) || !isIdentCharAscii(xml[j]);
                if (nextOk && (digitLen == 3 || digitLen == 6 || digitLen == 8)) {
                    std::string raw = xml.substr(i, j - i);
                    std::string norm = normalizeHexRgba(raw);
                    if (!norm.empty()) {
                        int spanLen = static_cast<int>(j - i); // ASCII hexadecimal: 1 byte == 1 UTF-16
                        matches.push_back(HexColorMatch{
                            raw,
                            norm,
                            utf16Pos,
                            utf16Pos + spanLen,
                            line,
                            digitLen == 8
                        });
                    }
                }
            }
        }

        if (uch == '\n') ++line;
        utf16Pos += utf16StepForByte(uch);
        ++i;
    }

    return matches;
}

// Analiza el documento XML/SVG en un solo recorrido lineal O(n):
// valida etiquetas con (línea, columna), extrae viewBox, jerarquía de bloques con sus
// atributos y rangos UTF-16 exactos para mutar el código sin perder comentarios ni formato.
std::string analyzeSvgToJson(const std::string& xml) {
    std::vector<SvgNode> nodes;
    std::vector<OpenFrame> stack;
    std::vector<RegionFrame> regionStack;
    std::vector<FoldRegion> folds;

    bool valid = true;
    int errorLine = 1;
    int errorCol = 1;
    std::string errorMessage;
    bool rootChecked = false;

    std::string rootViewBoxAttr;
    std::string rootWidthAttr;
    std::string rootHeightAttr;

    int line = 1;
    int col = 1;
    int utf16Pos = 0;
    size_t i = 0;
    const size_t n = xml.size();

    auto setError = [&](int l, int c, const std::string& msg) {
        if (valid) {
            valid = false;
            errorLine = std::max(1, l);
            errorCol = std::max(1, c);
            errorMessage = msg;
        }
    };

    while (i < n) {
        if (xml[i] != '<') {
            advancePos(xml, i, line, col, utf16Pos);
            continue;
        }

        // Comentario XML y detección de directivas <!-- #region Nombre --> / <!-- #endregion -->
        if (i + 3 < n && xml.compare(i, 4, "<!--") == 0) {
            int commentLine = line;
            int commentCol = col;
            size_t closePos = xml.find("-->", i + 4);
            if (closePos == std::string::npos) {
                setError(commentLine, commentCol, "Comentario XML sin cerrar");
                break;
            }
            std::string commentBody = trimAscii(xml.substr(i + 4, closePos - (i + 4)));
            std::string lowerBody = toLowerAscii(commentBody);
            if (lowerBody.rfind("#region", 0) == 0) {
                std::string label = trimAscii(commentBody.substr(7));
                regionStack.push_back(RegionFrame{
                    commentLine,
                    label.empty() ? "#region" : "#region " + label
                });
            } else if (lowerBody.rfind("#endregion", 0) == 0) {
                if (!regionStack.empty()) {
                    RegionFrame rf = regionStack.back();
                    regionStack.pop_back();
                    if (commentLine > rf.startLine) {
                        folds.push_back(FoldRegion{rf.startLine, commentLine, rf.label, "region"});
                    }
                }
            }

            size_t target = closePos + 3;
            while (i < target) advancePos(xml, i, line, col, utf16Pos);
            continue;
        }

        // Instrucción de procesamiento <?xml ... ?>
        if (i + 1 < n && xml[i + 1] == '?') {
            int piLine = line;
            int piCol = col;
            size_t closePos = xml.find("?>", i + 2);
            if (closePos == std::string::npos) {
                setError(piLine, piCol, "Declaracion <?xml?> sin cerrar");
                break;
            }
            size_t target = closePos + 2;
            while (i < target) advancePos(xml, i, line, col, utf16Pos);
            continue;
        }

        // Bloque CDATA <![CDATA[ ... ]]>
        if (i + 8 < n && xml.compare(i, 9, "<![CDATA[") == 0) {
            int cdataLine = line;
            int cdataCol = col;
            size_t closePos = xml.find("]]>", i + 9);
            if (closePos == std::string::npos) {
                setError(cdataLine, cdataCol, "Bloque CDATA sin cerrar");
                break;
            }
            size_t target = closePos + 3;
            while (i < target) advancePos(xml, i, line, col, utf16Pos);
            continue;
        }

        size_t tagByteStart = i;
        int tagStartUtf16 = utf16Pos;
        int tagStartLine = line;
        int tagStartCol = col;
        advancePos(xml, i, line, col, utf16Pos); // Salta '<'

        if (i >= n) {
            setError(tagStartLine, tagStartCol, "Etiqueta incompleta al final");
            break;
        }

        bool isClosing = false;
        if (xml[i] == '/') {
            isClosing = true;
            advancePos(xml, i, line, col, utf16Pos);
        }

        size_t nameStart = i;
        while (i < n && !std::isspace(static_cast<unsigned char>(xml[i])) && xml[i] != '>' && xml[i] != '/') {
            advancePos(xml, i, line, col, utf16Pos);
        }
        std::string tagName = xml.substr(nameStart, i - nameStart);
        if (tagName.empty()) {
            setError(tagStartLine, tagStartCol, "Nombre de etiqueta faltante");
            break;
        }

        if (isClosing) {
            while (i < n && std::isspace(static_cast<unsigned char>(xml[i]))) {
                advancePos(xml, i, line, col, utf16Pos);
            }
            if (i < n && xml[i] != '>') {
                setError(line, col, "Contenido inesperado en </" + tagName + ">");
            }
            while (i < n && xml[i] != '>') {
                advancePos(xml, i, line, col, utf16Pos);
            }
            if (i >= n) {
                setError(tagStartLine, tagStartCol, "Cierre </" + tagName + "> sin '>'");
                break;
            }
            advancePos(xml, i, line, col, utf16Pos); // Salta '>'

            if (stack.empty()) {
                setError(tagStartLine, tagStartCol, "Cierre inesperado </" + tagName + ">");
            } else if (stack.back().name != tagName) {
                setError(
                    tagStartLine,
                    tagStartCol,
                    "Se esperaba </" + stack.back().name + "> antes de </" + tagName + ">"
                );
            } else {
                OpenFrame open = stack.back();
                stack.pop_back();
                SvgNode& closedNode = nodes[open.nodeIndex];
                closedNode.endLine = line;
                closedNode.closeTagStartOffset = tagStartUtf16;
                closedNode.endOffset = utf16Pos;
                if (!open.hasChildElement && tagByteStart >= open.openTagEndByteIdx) {
                    closedNode.textContent = extractPlainTextWithoutComments(
                        xml.substr(open.openTagEndByteIdx, tagByteStart - open.openTagEndByteIdx)
                    );
                }

                std::string lowerTag = toLowerAscii(closedNode.tag);
                // Solo pliega contenedores estructurales multilínea (<g>, <defs>, <symbol>, gradientes, etc.).
                if (line > open.line && isStructuralFoldTag(lowerTag)) {
                    std::string label = "<" + closedNode.tag + (closedNode.id.empty() ? "" : "#" + closedNode.id) + ">";
                    folds.push_back(FoldRegion{open.line, line, label, "tag"});
                }
            }
            continue;
        }

        // Etiqueta de apertura o autocierre: lee atributos respetando comillas y orden original.
        std::string idAttr;
        std::string displayAttr;
        std::string vbAttr;
        std::string wAttr;
        std::string hAttr;
        int vbLine = tagStartLine;
        int vbCol = tagStartCol;
        bool hasVbAttr = false;
        std::vector<SvgNodeAttr> nodeAttrs;
        std::vector<std::string> seenAttrs;
        bool selfClosing = false;
        bool closedTag = false;

        while (i < n) {
            char ch = xml[i];
            if (std::isspace(static_cast<unsigned char>(ch))) {
                advancePos(xml, i, line, col, utf16Pos);
                continue;
            }
            if (ch == '/' && i + 1 < n && xml[i + 1] == '>') {
                selfClosing = true;
                closedTag = true;
                advancePos(xml, i, line, col, utf16Pos);
                advancePos(xml, i, line, col, utf16Pos);
                break;
            }
            if (ch == '>') {
                closedTag = true;
                advancePos(xml, i, line, col, utf16Pos);
                break;
            }
            if (ch == '<') {
                setError(tagStartLine, tagStartCol, "Etiqueta <" + tagName + "> sin cerrar");
                break;
            }

            size_t attrStart = i;
            int attrLine = line;
            int attrCol = col;
            while (i < n && !std::isspace(static_cast<unsigned char>(xml[i])) &&
                   xml[i] != '=' && xml[i] != '>' && xml[i] != '/' && xml[i] != '<') {
                advancePos(xml, i, line, col, utf16Pos);
            }
            std::string rawAttrName = xml.substr(attrStart, i - attrStart);
            std::string attrName = toLowerAscii(rawAttrName);

            while (i < n && std::isspace(static_cast<unsigned char>(xml[i]))) {
                advancePos(xml, i, line, col, utf16Pos);
            }

            std::string attrValue;
            if (i < n && xml[i] == '=') {
                advancePos(xml, i, line, col, utf16Pos);
                while (i < n && std::isspace(static_cast<unsigned char>(xml[i]))) {
                    advancePos(xml, i, line, col, utf16Pos);
                }
                if (i < n && (xml[i] == '"' || xml[i] == '\'')) {
                    char quote = xml[i];
                    int quoteLine = line;
                    int quoteCol = col;
                    advancePos(xml, i, line, col, utf16Pos);
                    size_t valStart = i;
                    while (i < n && xml[i] != quote) {
                        if (xml[i] == '<') {
                            setError(line, col, "Caracter '<' no permitido en '" + rawAttrName + "'");
                        }
                        advancePos(xml, i, line, col, utf16Pos);
                    }
                    if (i >= n) {
                        setError(quoteLine, quoteCol, "Comilla sin cerrar en " + attrName);
                        break;
                    }
                    attrValue = xml.substr(valStart, i - valStart);
                    advancePos(xml, i, line, col, utf16Pos); // Salta comilla de cierre
                } else if (!rawAttrName.empty()) {
                    int valLine = line;
                    int valCol = col;
                    size_t valStart = i;
                    while (i < n && !std::isspace(static_cast<unsigned char>(xml[i])) &&
                           xml[i] != '>' && xml[i] != '/' && xml[i] != '<') {
                        advancePos(xml, i, line, col, utf16Pos);
                    }
                    attrValue = xml.substr(valStart, i - valStart);
                    setError(
                        valLine,
                        valCol,
                        attrValue.empty()
                            ? "Falta valor entre comillas en '" + rawAttrName + "'"
                            : "Valor de '" + rawAttrName + "' sin comillas"
                    );
                }
            } else if (!rawAttrName.empty()) {
                setError(attrLine, attrCol, "Atributo '" + rawAttrName + "' sin '='");
            } else {
                advancePos(xml, i, line, col, utf16Pos);
            }

            if (!rawAttrName.empty()) {
                if (std::find(seenAttrs.begin(), seenAttrs.end(), rawAttrName) != seenAttrs.end()) {
                    setError(attrLine, attrCol, "Atributo duplicado '" + rawAttrName + "'");
                } else {
                    seenAttrs.push_back(rawAttrName);
                }
                nodeAttrs.push_back(SvgNodeAttr{rawAttrName, attrValue});
                if (attrName == "id") idAttr = attrValue;
                else if (attrName == "display") displayAttr = toLowerAscii(trimAscii(attrValue));
                else if (attrName == "viewbox") {
                    vbAttr = attrValue;
                    vbLine = attrLine;
                    vbCol = attrCol;
                    hasVbAttr = true;
                }
                else if (attrName == "width") wAttr = attrValue;
                else if (attrName == "height") hAttr = attrValue;
            }
        }

        if (!closedTag) {
            setError(tagStartLine, tagStartCol, "Etiqueta <" + tagName + "> sin cerrar");
            break;
        }

        if (!rootChecked) {
            rootChecked = true;
            if (toLowerAscii(tagName) != "svg") {
                setError(tagStartLine, tagStartCol, "La raiz debe ser <svg>");
            } else {
                rootViewBoxAttr = vbAttr;
                rootWidthAttr = wAttr;
                rootHeightAttr = hAttr;
                if (hasVbAttr) {
                    std::string vbErr = validateViewBoxStrict(vbAttr);
                    if (!vbErr.empty()) {
                        setError(vbLine, vbCol, vbErr);
                    }
                }
            }
        }

        // Si ya hay un contenedor abierto en la pila, lo marcamos como padre con hijos.
        int parentIdx = -1;
        if (!stack.empty()) {
            stack.back().hasChildElement = true;
            parentIdx = static_cast<int>(stack.back().nodeIndex);
        }

        size_t nodeIdx = nodes.size();
        int openEndUtf16 = utf16Pos;
        bool isMultilineTag = (line > tagStartLine);
        nodes.push_back(SvgNode{
            static_cast<int>(nodeIdx),
            parentIdx,
            tagName,
            idAttr,
            tagStartLine,
            line,
            static_cast<int>(stack.size()),
            displayAttr == "none",
            selfClosing,
            isMultilineTag,
            tagStartUtf16,
            openEndUtf16,
            openEndUtf16,
            -1,
            "",
            std::move(nodeAttrs)
        });

        if (!selfClosing) {
            stack.push_back(OpenFrame{tagName, tagStartLine, tagStartCol, nodeIdx, i, false});
        }
    }

    if (valid && !rootChecked) {
        setError(1, 1, "Documento SVG vacio");
    } else if (valid && !stack.empty()) {
        setError(stack.back().line, stack.back().col, "Etiqueta <" + stack.back().name + "> sin cerrar");
    }

    std::sort(folds.begin(), folds.end(), [](const FoldRegion& a, const FoldRegion& b) {
        if (a.startLine != b.startLine) return a.startLine < b.startLine;
        return a.endLine > b.endLine;
    });

    ViewBoxData vb = parseViewBoxAttrs(rootViewBoxAttr, rootWidthAttr, rootHeightAttr);
    std::vector<HexColorMatch> hexColors = scanHexColorsNative(xml);

    std::ostringstream json;
    json << "{";
    json << "\"valid\":" << (valid ? "true" : "false") << ",";
    json << "\"errorLine\":" << errorLine << ",";
    json << "\"errorCol\":" << errorCol << ",";
    json << "\"errorMessage\":\"" << escapeJson(errorMessage) << "\",";
    json << "\"nodeCount\":" << nodes.size() << ",";
    json << "\"lineCount\":" << line << ",";
    json << "\"byteCount\":" << xml.size() << ",";
    json << "\"viewBox\":{"
         << "\"minX\":" << vb.minX << ","
         << "\"minY\":" << vb.minY << ","
         << "\"width\":" << vb.width << ","
         << "\"height\":" << vb.height
         << "},";
    json << "\"nodes\":[";
    for (size_t idx = 0; idx < nodes.size(); ++idx) {
        const SvgNode& node = nodes[idx];
        if (idx > 0) json << ",";
        json << "{"
             << "\"index\":" << node.index << ","
             << "\"parentIndex\":" << node.parentIndex << ","
             << "\"tag\":\"" << escapeJson(node.tag) << "\","
             << "\"id\":\"" << escapeJson(node.id) << "\","
             << "\"startLine\":" << node.startLine << ","
             << "\"endLine\":" << node.endLine << ","
             << "\"depth\":" << node.depth << ","
             << "\"hidden\":" << (node.hidden ? "true" : "false") << ","
             << "\"selfClosing\":" << (node.selfClosing ? "true" : "false") << ","
             << "\"multilineTag\":" << (node.multilineTag ? "true" : "false") << ","
             << "\"startOffset\":" << node.startOffset << ","
             << "\"endOffset\":" << node.endOffset << ","
             << "\"openTagEndOffset\":" << node.openTagEndOffset << ","
             << "\"closeTagStartOffset\":" << node.closeTagStartOffset << ","
             << "\"textContent\":\"" << escapeJson(node.textContent) << "\","
             << "\"attrs\":[";
        for (size_t a = 0; a < node.attrs.size(); ++a) {
            if (a > 0) json << ",";
            json << "{"
                 << "\"name\":\"" << escapeJson(node.attrs[a].name) << "\","
                 << "\"value\":\"" << escapeJson(node.attrs[a].value) << "\""
                 << "}";
        }
        json << "]}";
    }
    json << "],";
    json << "\"folds\":[";
    for (size_t idx = 0; idx < folds.size(); ++idx) {
        const FoldRegion& f = folds[idx];
        if (idx > 0) json << ",";
        json << "{"
             << "\"startLine\":" << f.startLine << ","
             << "\"endLine\":" << f.endLine << ","
             << "\"label\":\"" << escapeJson(f.label) << "\","
             << "\"kind\":\"" << escapeJson(f.kind) << "\""
             << "}";
    }
    json << "],";
    json << "\"hexColors\":[";
    for (size_t idx = 0; idx < hexColors.size(); ++idx) {
        const HexColorMatch& hc = hexColors[idx];
        if (idx > 0) json << ",";
        json << "{"
             << "\"raw\":\"" << escapeJson(hc.raw) << "\","
             << "\"normalized\":\"" << escapeJson(hc.normalized) << "\","
             << "\"startOffset\":" << hc.startOffset << ","
             << "\"endOffset\":" << hc.endOffset << ","
             << "\"line\":" << hc.line << ","
             << "\"hasAlpha\":" << (hc.hasAlpha ? "true" : "false")
             << "}";
    }
    json << "]}";
    return json.str();
}

enum class TokenKind {
    OpenTag,
    CloseTag,
    SelfClosingTag,
    Comment,
    ProcInstr,
    Text
};

struct XmlToken {
    TokenKind kind;
    std::string raw;
    std::string rawOriginal;
    bool isMultiline;
};

std::string normalizeTagWhitespace(const std::string& rawTag) {
    std::string out;
    out.reserve(rawTag.size());
    bool inQuote = false;
    char quoteChar = '\0';
    bool lastWasSpace = false;

    for (size_t i = 0; i < rawTag.size(); ++i) {
        char c = rawTag[i];
        if (inQuote) {
            out += c;
            if (c == quoteChar) inQuote = false;
            continue;
        }
        if (c == '"' || c == '\'') {
            inQuote = true;
            quoteChar = c;
            lastWasSpace = false;
            out += c;
            continue;
        }
        if (std::isspace(static_cast<unsigned char>(c))) {
            if (!lastWasSpace && !out.empty()) {
                out += ' ';
                lastWasSpace = true;
            }
            continue;
        }
        lastWasSpace = false;
        out += c;
    }

    if (out.size() >= 2 && out.compare(out.size() - 2, 2, " >") == 0) {
        out.erase(out.size() - 2, 1);
    }
    return out;
}

std::string formatTagPreservingMultiline(const XmlToken& tok, const std::string& baseIndent) {
    if (!tok.isMultiline || (tok.kind != TokenKind::OpenTag && tok.kind != TokenKind::SelfClosingTag)) {
        return baseIndent + tok.raw;
    }
    const std::string& raw = tok.rawOriginal;
    if (raw.size() < 2 || raw.front() != '<' || raw.back() != '>') {
        return baseIndent + tok.raw;
    }

    size_t bodyEnd = raw.size() - 1;
    while (bodyEnd > 1 && std::isspace(static_cast<unsigned char>(raw[bodyEnd - 1]))) {
        --bodyEnd;
    }
    bool selfClosing = (tok.kind == TokenKind::SelfClosingTag && bodyEnd > 1 && raw[bodyEnd - 1] == '/');
    if (selfClosing) {
        --bodyEnd;
    }

    size_t i = 1;
    while (i < bodyEnd && std::isspace(static_cast<unsigned char>(raw[i]))) ++i;
    size_t nameStart = i;
    while (i < bodyEnd && !std::isspace(static_cast<unsigned char>(raw[i]))) ++i;
    std::string tagName = raw.substr(nameStart, i - nameStart);
    if (tagName.empty()) {
        return baseIndent + tok.raw;
    }

    std::vector<std::string> attrs;
    while (i < bodyEnd) {
        while (i < bodyEnd && std::isspace(static_cast<unsigned char>(raw[i]))) ++i;
        if (i >= bodyEnd) break;
        std::string attr;
        bool inQuote = false;
        char q = '\0';
        while (i < bodyEnd) {
            char c = raw[i];
            if (inQuote) {
                attr += c;
                if (c == q) inQuote = false;
                ++i;
            } else if (c == '"' || c == '\'') {
                inQuote = true;
                q = c;
                attr += c;
                ++i;
            } else if (std::isspace(static_cast<unsigned char>(c))) {
                size_t look = i;
                while (look < bodyEnd && std::isspace(static_cast<unsigned char>(raw[look]))) ++look;
                bool keepTogether = (!attr.empty() && attr.back() == '=') ||
                    (look < bodyEnd && raw[look] == '=');
                if (keepTogether && look < bodyEnd) {
                    i = look;
                } else {
                    break;
                }
            } else {
                attr += c;
                ++i;
            }
        }
        if (!attr.empty()) attrs.push_back(attr);
    }

    if (attrs.empty()) {
        return baseIndent + tok.raw;
    }

    std::string out = baseIndent + "<" + tagName;
    for (const std::string& attr : attrs) {
        out += '\n';
        out += baseIndent;
        out += attr;
    }
    out += '\n';
    out += baseIndent;
    out += (selfClosing ? "/>" : ">");
    return out;
}

std::vector<XmlToken> tokenizeXml(const std::string& xml) {
    std::vector<XmlToken> tokens;
    size_t i = 0;
    const size_t n = xml.size();

    while (i < n) {
        if (xml[i] != '<') {
            size_t next = xml.find('<', i);
            if (next == std::string::npos) next = n;
            std::string txt = trimAscii(xml.substr(i, next - i));
            if (!txt.empty()) {
                tokens.push_back(XmlToken{TokenKind::Text, txt, txt, false});
            }
            i = next;
            continue;
        }

        if (i + 3 < n && xml.compare(i, 4, "<!--") == 0) {
            size_t closePos = xml.find("-->", i + 4);
            size_t end = (closePos == std::string::npos) ? n : closePos + 3;
            std::string comment = xml.substr(i, end - i);
            tokens.push_back(XmlToken{TokenKind::Comment, comment, comment, false});
            i = end;
            continue;
        }

        if (i + 1 < n && xml[i + 1] == '?') {
            size_t closePos = xml.find("?>", i + 2);
            size_t end = (closePos == std::string::npos) ? n : closePos + 2;
            std::string pi = xml.substr(i, end - i);
            tokens.push_back(XmlToken{TokenKind::ProcInstr, pi, pi, false});
            i = end;
            continue;
        }

        size_t start = i;
        ++i;
        bool inQuote = false;
        char quote = '\0';
        while (i < n) {
            char c = xml[i];
            if (inQuote) {
                if (c == quote) inQuote = false;
            } else {
                if (c == '"' || c == '\'') {
                    inQuote = true;
                    quote = c;
                } else if (c == '>') {
                    ++i;
                    break;
                }
            }
            ++i;
        }

        std::string orig = xml.substr(start, i - start);
        bool hasNewline = (orig.find('\n') != std::string::npos);
        std::string raw = normalizeTagWhitespace(orig);
        if (raw.size() >= 2 && raw[1] == '/') {
            tokens.push_back(XmlToken{TokenKind::CloseTag, raw, orig, hasNewline});
        } else if (raw.size() >= 2 && raw[raw.size() - 2] == '/') {
            tokens.push_back(XmlToken{TokenKind::SelfClosingTag, raw, orig, hasNewline});
        } else {
            tokens.push_back(XmlToken{TokenKind::OpenTag, raw, orig, hasNewline});
        }
    }
    return tokens;
}

// Formateador XML/SVG en C++ con ancho de sangría configurable (2 o 4 espacios).
// Preserva etiquetas escritas en múltiples líneas conservando un atributo por línea.
std::string formatSvgNative(const std::string& xml, bool minify, int indentWidth) {
    std::vector<XmlToken> tokens = tokenizeXml(xml);
    if (tokens.empty()) return xml;

    const int safeIndent = (indentWidth == 4) ? 4 : 2;

    if (minify) {
        std::string out;
        out.reserve(xml.size());
        for (const XmlToken& tok : tokens) {
            if (tok.kind == TokenKind::Comment) continue;
            if (tok.kind == TokenKind::SelfClosingTag) {
                std::string compact = tok.raw;
                if (compact.size() >= 3 && compact.compare(compact.size() - 3, 3, " />") == 0) {
                    compact.erase(compact.size() - 3, 1);
                }
                out += compact;
            } else {
                out += tok.raw;
            }
        }
        return out;
    }

    std::string out;
    out.reserve(xml.size() + 64);
    int indent = 0;

    auto makeIndent = [&](int level) -> std::string {
        return std::string(static_cast<size_t>(level * safeIndent), ' ');
    };

    for (size_t idx = 0; idx < tokens.size(); ++idx) {
        const XmlToken& tok = tokens[idx];
        if (tok.kind == TokenKind::CloseTag) {
            indent = std::max(0, indent - 1);
            out += makeIndent(indent);
            out += tok.raw;
            if (idx + 1 < tokens.size()) out += '\n';
        } else if (tok.kind == TokenKind::OpenTag) {
            if (!tok.isMultiline &&
                idx + 2 < tokens.size() &&
                tokens[idx + 1].kind == TokenKind::Text &&
                tokens[idx + 2].kind == TokenKind::CloseTag) {
                out += makeIndent(indent);
                out += tok.raw;
                out += tokens[idx + 1].raw;
                out += tokens[idx + 2].raw;
                idx += 2;
                if (idx + 1 < tokens.size()) out += '\n';
            } else {
                out += formatTagPreservingMultiline(tok, makeIndent(indent));
                ++indent;
                if (idx + 1 < tokens.size()) out += '\n';
            }
        } else {
            out += formatTagPreservingMultiline(tok, makeIndent(indent));
            if (idx + 1 < tokens.size()) out += '\n';
        }
    }
    return out;
}

// Genera una copia limpia del SVG eliminando comentarios (incluidos #region/#endregion)
// y normalizando la indentación sin modificar el buffer editable del usuario.
std::string cleanSvgCopyNative(const std::string& xml, int indentWidth) {
    std::vector<XmlToken> allTokens = tokenizeXml(xml);
    std::vector<XmlToken> cleanTokens;
    cleanTokens.reserve(allTokens.size());

    for (const XmlToken& tok : allTokens) {
        if (tok.kind == TokenKind::Comment) continue;
        cleanTokens.push_back(tok);
    }
    if (cleanTokens.empty()) return "";

    const int safeIndent = (indentWidth == 4) ? 4 : 2;
    std::string out;
    out.reserve(xml.size());
    int indent = 0;

    auto makeIndent = [&](int level) -> std::string {
        return std::string(static_cast<size_t>(level * safeIndent), ' ');
    };

    for (size_t idx = 0; idx < cleanTokens.size(); ++idx) {
        const XmlToken& tok = cleanTokens[idx];
        if (tok.kind == TokenKind::CloseTag) {
            indent = std::max(0, indent - 1);
            out += makeIndent(indent);
            out += tok.raw;
            if (idx + 1 < cleanTokens.size()) out += '\n';
        } else if (tok.kind == TokenKind::OpenTag) {
            if (!tok.isMultiline &&
                idx + 2 < cleanTokens.size() &&
                cleanTokens[idx + 1].kind == TokenKind::Text &&
                cleanTokens[idx + 2].kind == TokenKind::CloseTag) {
                out += makeIndent(indent);
                out += tok.raw;
                out += cleanTokens[idx + 1].raw;
                out += cleanTokens[idx + 2].raw;
                idx += 2;
                if (idx + 1 < cleanTokens.size()) out += '\n';
            } else {
                out += formatTagPreservingMultiline(tok, makeIndent(indent));
                ++indent;
                if (idx + 1 < cleanTokens.size()) out += '\n';
            }
        } else {
            out += formatTagPreservingMultiline(tok, makeIndent(indent));
            if (idx + 1 < cleanTokens.size()) out += '\n';
        }
    }
    return out;
}

} // namespace

// Puntos de entrada JNI: JniUtf8Guard libera la cadena UTF-8 de la JVM al salir del ámbito
// y NewStringUTF copia el resultado de C++ hacia un jstring administrado por Android Runtime.
extern "C" JNIEXPORT jstring JNICALL
Java_com_lithiumr2_svgeditor_editor_SvgNativeBridge_nativeAnalyzeSvg(
    JNIEnv* env,
    jobject /* this */,
    jstring svgCode
) {
    JniUtf8Guard guard(env, svgCode);
    std::string jsonResult = analyzeSvgToJson(guard.str());
    return env->NewStringUTF(jsonResult.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_lithiumr2_svgeditor_editor_SvgNativeBridge_nativeFormatSvg(
    JNIEnv* env,
    jobject /* this */,
    jstring svgCode,
    jboolean minify
) {
    JniUtf8Guard guard(env, svgCode);
    std::string formatted = formatSvgNative(guard.str(), minify == JNI_TRUE, 2);
    return env->NewStringUTF(formatted.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_lithiumr2_svgeditor_editor_SvgNativeBridge_nativeFormatSvgWithIndent(
    JNIEnv* env,
    jobject /* this */,
    jstring svgCode,
    jboolean minify,
    jint indentWidth
) {
    JniUtf8Guard guard(env, svgCode);
    std::string formatted = formatSvgNative(guard.str(), minify == JNI_TRUE, static_cast<int>(indentWidth));
    return env->NewStringUTF(formatted.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_lithiumr2_svgeditor_editor_SvgNativeBridge_nativeCleanSvgCopy(
    JNIEnv* env,
    jobject /* this */,
    jstring svgCode,
    jint indentWidth
) {
    JniUtf8Guard guard(env, svgCode);
    std::string cleaned = cleanSvgCopyNative(guard.str(), static_cast<int>(indentWidth));
    return env->NewStringUTF(cleaned.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_lithiumr2_svgeditor_editor_SvgNativeBridge_nativeScanHexColors(
    JNIEnv* env,
    jobject /* this */,
    jstring svgCode
) {
    JniUtf8Guard guard(env, svgCode);
    std::vector<HexColorMatch> hexColors = scanHexColorsNative(guard.str());
    std::ostringstream json;
    json << "[";
    for (size_t idx = 0; idx < hexColors.size(); ++idx) {
        const HexColorMatch& hc = hexColors[idx];
        if (idx > 0) json << ",";
        json << "{"
             << "\"raw\":\"" << escapeJson(hc.raw) << "\","
             << "\"normalized\":\"" << escapeJson(hc.normalized) << "\","
             << "\"startOffset\":" << hc.startOffset << ","
             << "\"endOffset\":" << hc.endOffset << ","
             << "\"line\":" << hc.line << ","
             << "\"hasAlpha\":" << (hc.hasAlpha ? "true" : "false")
             << "}";
    }
    json << "]";
    return env->NewStringUTF(json.str().c_str());
}
