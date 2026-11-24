package is.toxic.tbank.sdk.config;

import java.util.Locale;

/**
 * Утилита нормализации и валидации адреса сервиса TINKOFF INVEST API.
 *
 * <p>Применяется единым образом для REST-адреса (свойство {@code platforms.t-bank.url}) и для
 * вывода адреса gRPC-канала, чтобы оба транспорта интерпретировали значение одинаково.
 *
 * <p>Правила нормализации:
 * <ul>
 *   <li>обрамляющие пробелы отбрасываются;</li>
 *   <li>адрес должен быть абсолютным, то есть содержать схему {@code http} или {@code https} и хост;</li>
 *   <li>закрывающие слэши в конце отбрасываются, чтобы исключить двойной слэш при склейке с путём запроса;</li>
 *   <li>остальная часть адреса (схема, хост, порт, путь) сохраняется ровно в том виде, в котором задана.</li>
 * </ul>
 *
 * <p>Парсинг выполняется без {@code java.net.URI}, чтобы сообщения об ошибках были одинаковыми для
 * всех видов некорректных значений и всегда содержали полный путь свойства.
 *
 * <p>Все методы выбрасывают {@link IllegalArgumentException} с полным путём свойства в сообщении,
 * чтобы причину ошибки конфигурации было видно в логах запуска.
 */
public final class TinkoffUrl {

    /** Разделитель схемы и authority в абсолютном URL. */
    private static final String SCHEME_SEPARATOR = "://";

    /**
     * Запрещает создание экземпляров: класс содержит только статические методы.
     */
    private TinkoffUrl() {
    }

    /**
     * Проверяет, что значение отсутствует или состоит только из пробелов.
     *
     * @param value проверяемое значение
     * @return {@code true}, если значение пустое
     */
    public static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * Нормализует адрес сервиса.
     *
     * @param raw      исходное значение адреса; может быть {@code null} или пустым
     * @param property полный путь свойства, используемый в сообщении об ошибке
     * @return нормализованный адрес либо {@code null}, если значение пустое
     * @throws IllegalArgumentException если адрес неполный или синтаксически некорректный
     */
    public static String normalize(String raw, String property) {
        if (isBlank(raw)) {
            return null;
        }
        String trimmed = raw.trim();
        String scheme = schemeOf(trimmed, property);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new IllegalArgumentException(property + " must use scheme http or https, but was '" + trimmed + "'");
        }
        // Проверка хоста и порта выполняется даже когда порт не используется в REST-адресе:
        // так одна и та же опечатка даёт одну и ту же ошибку для REST и для gRPC.
        hostAndPort(authorityOf(trimmed, property), trimmed, property);
        return stripTrailingSlashes(trimmed);
    }

    /**
     * Возвращает адрес {@code host:port} из указанного URL.
     *
     * <p>Порт берётся из URL; если порт не указан, используется {@value TinkoffMode#DEFAULT_PORT}
     * для схемы {@code https} и 80 для схемы {@code http}.
     *
     * @param url      абсолютный URL вида {@code https://host[:port][/path]}
     * @param property полный путь свойства, используемый в сообщении об ошибке
     * @return адрес вида {@code host:443}
     * @throws IllegalArgumentException если URL неполный или синтаксически некорректный
     */
    public static String authority(String url, String property) {
        String normalized = normalize(url, property);
        if (normalized == null) {
            throw new IllegalArgumentException(property + " must be a non-blank URL");
        }
        String scheme = schemeOf(normalized, property);
        HostAndPort hostAndPort = hostAndPort(authorityOf(normalized, property), normalized, property);
        int port = hostAndPort.port() >= 0 ? hostAndPort.port() : ("http".equals(scheme) ? 80 : TinkoffMode.DEFAULT_PORT);
        return hostAndPort.host() + ":" + port;
    }

    /**
     * Возвращает схему адреса в нижнем регистре.
     *
     * @param value    нормализуемое значение адреса
     * @param property полный путь свойства, используемый в сообщении об ошибке
     * @return схема без двоеточия, например {@code https}
     * @throws IllegalArgumentException если схема отсутствует или синтаксически некорректна
     */
    private static String schemeOf(String value, String property) {
        int separator = value.indexOf(SCHEME_SEPARATOR);
        if (separator <= 0) {
            throw new IllegalArgumentException(property + " must be an absolute URL with scheme http or https,"
                    + " but was '" + value + "' (missing scheme)");
        }
        String scheme = value.substring(0, separator);
        if (!isAsciiLetter(scheme.charAt(0))) {
            throw new IllegalArgumentException(property + " must be a valid URL: scheme must start with a letter,"
                    + " but was '" + value + "'");
        }
        for (int i = 1; i < scheme.length(); i++) {
            char c = scheme.charAt(i);
            if (!(isAsciiLetter(c) || Character.isDigit(c) || c == '+' || c == '-' || c == '.')) {
                throw new IllegalArgumentException(property + " must be a valid URL: invalid scheme '" + scheme
                        + "' (value '" + value + "')");
            }
        }
        return scheme.toLowerCase(Locale.ROOT);
    }

    /**
     * Возвращает authority-часть адреса (всё между {@code ://} и первым {@code /}, {@code ?} или {@code #}).
     *
     * @param value    нормализуемое значение адреса
     * @param property полный путь свойства, используемый в сообщении об ошибке
     * @return authority без обработки хоста и порта
     */
    private static String authorityOf(String value, String property) {
        int start = value.indexOf(SCHEME_SEPARATOR) + SCHEME_SEPARATOR.length();
        int end = value.length();
        for (int i = start; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        return value.substring(start, end);
    }

    /**
     * Разбирает authority-часть на хост и порт.
     *
     * @param authority authority-часть адреса
     * @param value     исходное значение адреса, используемое в сообщениях об ошибке
     * @param property  полный путь свойства, используемый в сообщении об ошибке
     * @return хост и порт ({@code -1}, если порт не указан)
     * @throws IllegalArgumentException если хост отсутствует, порт некорректен или адрес синтаксически неверен
     */
    private static HostAndPort hostAndPort(String authority, String value, String property) {
        String hostPort = authority;
        int userInfoSeparator = hostPort.lastIndexOf('@');
        if (userInfoSeparator >= 0) {
            hostPort = hostPort.substring(userInfoSeparator + 1);
        }
        if (hostPort.isBlank()) {
            throw new IllegalArgumentException(property + " must include host, but was '" + value + "'");
        }
        if (hostPort.startsWith("[")) {
            int closingBracket = hostPort.indexOf(']');
            if (closingBracket < 0) {
                throw new IllegalArgumentException(property + " must be a valid URL: unterminated IPv6 host literal"
                        + " (value '" + value + "')");
            }
            String host = hostPort.substring(0, closingBracket + 1);
            String tail = hostPort.substring(closingBracket + 1);
            int port = -1;
            if (!tail.isEmpty()) {
                if (tail.charAt(0) != ':') {
                    throw new IllegalArgumentException(property + " must be a valid URL: unexpected characters after"
                            + " IPv6 host literal (value '" + value + "')");
                }
                port = parsePort(tail.substring(1), property, value);
            }
            if (!isIPv6Literal(host)) {
                throw new IllegalArgumentException(property + " must include a valid host, but was '" + value + "'");
            }
            return new HostAndPort(host, port);
        }

        int colon = hostPort.indexOf(':');
        String host = colon < 0 ? hostPort : hostPort.substring(0, colon);
        int port = colon < 0 ? -1 : parsePort(hostPort.substring(colon + 1), property, value);
        if (!isHostname(host)) {
            throw new IllegalArgumentException(property + " must include a valid host, but was '" + value + "'");
        }
        return new HostAndPort(host, port);
    }

    /**
     * Разбирает строку порта.
     *
     * @param raw      строка порта
     * @param property полный путь свойства, используемый в сообщении об ошибке
     * @param value    исходное значение адреса, используемое в сообщениях об ошибке
     * @return номер порта
     * @throws IllegalArgumentException если порт не является числом или выходит за допустимый диапазон
     */
    private static int parsePort(String raw, String property, String value) {
        if (raw.isEmpty()) {
            throw new IllegalArgumentException(property + " must include a valid port, but was '" + value + "'");
        }
        for (int i = 0; i < raw.length(); i++) {
            if (!Character.isDigit(raw.charAt(i))) {
                throw new IllegalArgumentException(property + " must include a valid port, but was '" + value + "'");
            }
        }
        try {
            int port = Integer.parseInt(raw);
            if (port < 0 || port > 65535) {
                throw new IllegalArgumentException(property + " must include a port in range 0..65535, but was '"
                        + value + "'");
            }
            return port;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(property + " must include a port in range 0..65535, but was '"
                    + value + "'", ex);
        }
    }

    /**
     * Проверяет, что строка является допустимым DNS-именем или IPv4-адресом.
     *
     * @param host проверяемый хост
     * @return {@code true}, если хост корректен
     */
    private static boolean isHostname(String host) {
        if (host.isEmpty()) {
            return false;
        }
        boolean labelStarted = false;
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (c == '.') {
                if (!labelStarted) {
                    return false;
                }
                labelStarted = false;
                continue;
            }
            if (!(isAsciiLetter(c) || Character.isDigit(c) || c == '-')) {
                return false;
            }
            labelStarted = true;
        }
        return labelStarted;
    }

    /**
     * Проверяет, что строка является корректным IPv6-литералом в квадратных скобках.
     *
     * @param host проверяемый хост вида {@code [::1]}
     * @return {@code true}, если хост корректен
     */
    private static boolean isIPv6Literal(String host) {
        if (host.length() < 4 || host.charAt(0) != '[' || host.charAt(host.length() - 1) != ']') {
            return false;
        }
        for (int i = 1; i < host.length() - 1; i++) {
            char c = host.charAt(i);
            if (!(isAsciiLetter(c) || Character.isDigit(c) || c == ':' || c == '.')) {
                return false;
            }
        }
        return true;
    }

    /**
     * Проверяет, что символ является латинской буквой.
     *
     * @param c проверяемый символ
     * @return {@code true}, если символ находится в диапазоне {@code a-z} или {@code A-Z}
     */
    private static boolean isAsciiLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    /**
     * Отбрасывает завершающие слэши адреса.
     *
     * <p>Нужно, чтобы путь запроса не склеивался с базовым адресом через двойной слэш.
     * Если адрес состоит только из слэшей, возвращается пустая строка.
     *
     * @param value адрес без обрамляющих пробелов
     * @return адрес без завершающих слэшей
     */
    private static String stripTrailingSlashes(String value) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == '/') {
            end--;
        }
        return value.substring(0, end);
    }

    /**
     * Разобранные хост и порт адреса сервиса.
     *
     * @param host хост без схемы и порта
     * @param port номер порта либо {@code -1}, если порт в адресе не указан
     */
    private record HostAndPort(String host, int port) {
    }
}
