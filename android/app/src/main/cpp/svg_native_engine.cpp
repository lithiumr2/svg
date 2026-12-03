#include <jni.h>
#include <algorithm>
#include <cctype>
#include <cstdio>
#include <cstdlib>
#include <sstream>
#include <string>
#include <vector>

namespace {

// RAII para liberar automáticamente el puntero UTF-8 de JNI al salir del ámbito
// y evitar fugas de memoria nativa ante retornos tempranos.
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

struct SvgNode {
    std::string tag;
    std::string id;
    int startLine;
    int endLine;
    int depth;
    bool hidden;
    bool selfClosing;
};

struct OpenFrame {
    std::string name;
    int line;
    size_t nodeIndex;
};

struct ViewBoxData {
    double minX = 0.0;
    double minY = 0.0;
    double width = 32.0;
    double height = 32.0;
};

std::string toLowerAscii(std::string s) {
    for (char& c : s) {
        c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    }
    return s;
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

// Motor de análisis en un solo recorrido: valida etiquetas XML, calcula métricas,
// extrae viewBox y construye el árbol de capas con líneas de inicio/fin.
std::string analyzeSvgToJson(const std::string& xml) {
    std::vector<SvgNode> nodes;
    std::vector<OpenFrame> stack;

    bool valid = true;
    int errorLine = 1;
    std::string errorMessage;
    bool rootChecked = false;

    std::string rootViewBoxAttr;
    std::string rootWidthAttr;
    std::string rootHeightAttr;

    int line = 1;
    size_t i = 0;
    const size_t n = xml.size();

    auto setError = [&](int l, const std::string& msg) {
        if (valid) {
            valid = false;
            errorLine = std::max(1, l);
            errorMessage = msg;
        }
    };

    while (i < n) {
        char c = xml[i];
        if (c == '\n') {
            ++line;
            ++i;
            continue;
        }

        if (c != '<') {
            ++i;
            continue;
        }

        // Comentario XML <!-- ... -->
        if (i + 3 < n && xml.compare(i, 4, "<!--") == 0) {
            int commentStartLine = line;
            size_t closePos = xml.find("-->", i + 4);
            if (closePos == std::string::npos) {
                setError(commentStartLine, "Comentario XML sin cerrar");
                break;
            }
            for (size_t k = i + 4; k < closePos; ++k) {
                if (xml[k] == '\n') ++line;
            }
            i = closePos + 3;
            continue;
        }

        // Instrucción de procesamiento <?xml ... ?>
        if (i + 1 < n && xml[i + 1] == '?') {
            int piLine = line;
            size_t closePos = xml.find("?>", i + 2);
            if (closePos == std::string::npos) {
                setError(piLine, "Declaracion <?xml?> sin cerrar");
                break;
            }
            for (size_t k = i + 2; k < closePos; ++k) {
                if (xml[k] == '\n') ++line;
            }
            i = closePos + 2;
            continue;
        }

        // Bloque CDATA <![CDATA[ ... ]]>
        if (i + 8 < n && xml.compare(i, 9, "<![CDATA[") == 0) {
            int cdataLine = line;
            size_t closePos = xml.find("]]>", i + 9);
            if (closePos == std::string::npos) {
                setError(cdataLine, "Bloque CDATA sin cerrar");
                break;
            }
            for (size_t k = i + 9; k < closePos; ++k) {
                if (xml[k] == '\n') ++line;
            }
            i = closePos + 3;
            continue;
        }

        int tagStartLine = line;
        ++i; // Salta '<'
        if (i >= n) {
            setError(tagStartLine, "Etiqueta incompleta al final");
            break;
        }

        bool isClosing = false;
        if (xml[i] == '/') {
            isClosing = true;
            ++i;
        }

        size_t nameStart = i;
        while (i < n && !std::isspace(static_cast<unsigned char>(xml[i])) && xml[i] != '>' && xml[i] != '/') {
            ++i;
        }
        std::string tagName = xml.substr(nameStart, i - nameStart);
        if (tagName.empty()) {
            setError(tagStartLine, "Nombre de etiqueta faltante");
            break;
        }

        if (isClosing) {
            while (i < n && xml[i] != '>') {
                if (xml[i] == '\n') ++line;
                ++i;
            }
            if (i >= n) {
                setError(tagStartLine, "Etiqueta de cierre </" + tagName + "> sin '>'");
                break;
            }
            ++i; // Salta '>'

            if (stack.empty()) {
                setError(tagStartLine, "Cierre inesperado </" + tagName + ">");
            } else if (stack.back().name != tagName) {
                setError(
                    tagStartLine,
                    "Se esperaba </" + stack.back().name + "> antes de </" + tagName + ">"
                );
            } else {
                nodes[stack.back().nodeIndex].endLine = line;
                stack.pop_back();
            }
            continue;
        }

        // Etiqueta de apertura o autocierre: lee atributos respetando comillas.
        std::string idAttr;
        std::string displayAttr;
        std::string vbAttr;
        std::string wAttr;
        std::string hAttr;
        bool selfClosing = false;
        bool closedTag = false;

        while (i < n) {
            char ch = xml[i];
            if (ch == '\n') {
                ++line;
                ++i;
                continue;
            }
            if (std::isspace(static_cast<unsigned char>(ch))) {
                ++i;
                continue;
            }
            if (ch == '/' && i + 1 < n && xml[i + 1] == '>') {
                selfClosing = true;
                closedTag = true;
                i += 2;
                break;
            }
            if (ch == '>') {
                closedTag = true;
                ++i;
                break;
            }
            if (ch == '<') {
                setError(tagStartLine, "Etiqueta <" + tagName + "> sin cerrar");
                break;
            }

            // Lee nombre de atributo
            size_t attrStart = i;
            while (i < n && !std::isspace(static_cast<unsigned char>(xml[i])) &&
                   xml[i] != '=' && xml[i] != '>' && xml[i] != '/' && xml[i] != '<') {
                ++i;
            }
            std::string attrName = toLowerAscii(xml.substr(attrStart, i - attrStart));

            while (i < n && std::isspace(static_cast<unsigned char>(xml[i]))) {
                if (xml[i] == '\n') ++line;
                ++i;
            }

            std::string attrValue;
            if (i < n && xml[i] == '=') {
                ++i;
                while (i < n && std::isspace(static_cast<unsigned char>(xml[i]))) {
                    if (xml[i] == '\n') ++line;
                    ++i;
                }
                if (i < n && (xml[i] == '"' || xml[i] == '\'')) {
                    char quote = xml[i];
                    ++i;
                    size_t valStart = i;
                    while (i < n && xml[i] != quote) {
                        if (xml[i] == '\n') ++line;
                        ++i;
                    }
                    if (i >= n) {
                        setError(line, "Comilla sin cerrar en atributo " + attrName);
                        break;
                    }
                    attrValue = xml.substr(valStart, i - valStart);
                    ++i; // Salta comilla de cierre
                }
            } else if (attrName.empty()) {
                ++i;
            }

            if (attrName == "id") idAttr = attrValue;
            else if (attrName == "display") displayAttr = toLowerAscii(trimAscii(attrValue));
            else if (attrName == "viewbox") vbAttr = attrValue;
            else if (attrName == "width") wAttr = attrValue;
            else if (attrName == "height") hAttr = attrValue;
        }

        if (!closedTag) {
            setError(tagStartLine, "Etiqueta <" + tagName + "> sin cerrar");
            break;
        }

        if (!rootChecked) {
            rootChecked = true;
            if (toLowerAscii(tagName) != "svg") {
                setError(tagStartLine, "La raiz debe ser <svg>");
            } else {
                rootViewBoxAttr = vbAttr;
                rootWidthAttr = wAttr;
                rootHeightAttr = hAttr;
            }
        }

        size_t nodeIdx = nodes.size();
        nodes.push_back(SvgNode{
            tagName,
            idAttr,
            tagStartLine,
            line,
            static_cast<int>(stack.size()),
            displayAttr == "none",
            selfClosing
        });

        if (!selfClosing) {
            stack.push_back(OpenFrame{tagName, tagStartLine, nodeIdx});
        }
    }

    if (valid && !rootChecked) {
        setError(1, "Documento SVG vacio");
    } else if (valid && !stack.empty()) {
        setError(stack.back().line, "Etiqueta <" + stack.back().name + "> sin cerrar");
    }

    ViewBoxData vb = parseViewBoxAttrs(rootViewBoxAttr, rootWidthAttr, rootHeightAttr);

    std::ostringstream json;
    json << "{";
    json << "\"valid\":" << (valid ? "true" : "false") << ",";
    json << "\"errorLine\":" << errorLine << ",";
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
             << "\"tag\":\"" << escapeJson(node.tag) << "\","
             << "\"id\":\"" << escapeJson(node.id) << "\","
             << "\"startLine\":" << node.startLine << ","
             << "\"endLine\":" << node.endLine << ","
             << "\"depth\":" << node.depth << ","
             << "\"hidden\":" << (node.hidden ? "true" : "false") << ","
             << "\"selfClosing\":" << (node.selfClosing ? "true" : "false")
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

    // Limpia espacio sobrante antes de '>' o '/>'
    if (out.size() >= 3 && out.compare(out.size() - 3, 3, " />") == 0) {
        // Conserva un espacio legible antes de '/>' en modo formateado
    } else if (out.size() >= 2 && out.compare(out.size() - 2, 2, " >") == 0) {
        out.erase(out.size() - 2, 1);
    }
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
                tokens.push_back(XmlToken{TokenKind::Text, txt});
            }
            i = next;
            continue;
        }

        if (i + 3 < n && xml.compare(i, 4, "<!--") == 0) {
            size_t closePos = xml.find("-->", i + 4);
            size_t end = (closePos == std::string::npos) ? n : closePos + 3;
            tokens.push_back(XmlToken{TokenKind::Comment, xml.substr(i, end - i)});
            i = end;
            continue;
        }

        if (i + 1 < n && xml[i + 1] == '?') {
            size_t closePos = xml.find("?>", i + 2);
            size_t end = (closePos == std::string::npos) ? n : closePos + 2;
            tokens.push_back(XmlToken{TokenKind::ProcInstr, xml.substr(i, end - i)});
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

        std::string raw = normalizeTagWhitespace(xml.substr(start, i - start));
        if (raw.size() >= 2 && raw[1] == '/') {
            tokens.push_back(XmlToken{TokenKind::CloseTag, raw});
        } else if (raw.size() >= 2 && raw[raw.size() - 2] == '/') {
            tokens.push_back(XmlToken{TokenKind::SelfClosingTag, raw});
        } else {
            tokens.push_back(XmlToken{TokenKind::OpenTag, raw});
        }
    }
    return tokens;
}

std::string formatSvgNative(const std::string& xml, bool minify) {
    std::vector<XmlToken> tokens = tokenizeXml(xml);
    if (tokens.empty()) return xml;

    if (minify) {
        std::string out;
        out.reserve(xml.size());
        for (const XmlToken& tok : tokens) {
            if (tok.kind == TokenKind::Comment) continue;
            if (tok.kind == TokenKind::SelfClosingTag) {
                // En minificado elimina el espacio previo a '/>'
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

    auto appendIndent = [&](int level) {
        for (int s = 0; s < level * 2; ++s) out += ' ';
    };

    for (size_t idx = 0; idx < tokens.size(); ++idx) {
        const XmlToken& tok = tokens[idx];
        if (tok.kind == TokenKind::CloseTag) {
            indent = std::max(0, indent - 1);
            appendIndent(indent);
            out += tok.raw;
            if (idx + 1 < tokens.size()) out += '\n';
        } else if (tok.kind == TokenKind::OpenTag) {
            // Mantiene en una sola línea <tag>texto</tag> cuando no hay hijos
            if (idx + 2 < tokens.size() &&
                tokens[idx + 1].kind == TokenKind::Text &&
                tokens[idx + 2].kind == TokenKind::CloseTag) {
                appendIndent(indent);
                out += tok.raw;
                out += tokens[idx + 1].raw;
                out += tokens[idx + 2].raw;
                idx += 2;
                if (idx + 1 < tokens.size()) out += '\n';
            } else {
                appendIndent(indent);
                out += tok.raw;
                ++indent;
                if (idx + 1 < tokens.size()) out += '\n';
            }
        } else {
            appendIndent(indent);
            out += tok.raw;
            if (idx + 1 < tokens.size()) out += '\n';
        }
    }
    return out;
}

} // namespace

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
    std::string formatted = formatSvgNative(guard.str(), minify == JNI_TRUE);
    return env->NewStringUTF(formatted.c_str());
}
