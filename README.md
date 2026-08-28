# Session13_b1 - Multi-server MCP Client trên Windows

Project Spring Boot cấu hình thủ công hai `McpSyncClient` dùng Stdio Transport:

- Postgres: `npx @modelcontextprotocol/server-postgres`
- FileSystem: `npx @modelcontextprotocol/server-filesystem C:/data/logistics/`

Project dùng Lombok cho configuration properties và không khai báo Java `record`.

## Chạy ứng dụng

Yêu cầu: Java 21+, Node.js/NPX, thư mục `C:/data/logistics/` và PostgreSQL nếu muốn thực thi câu SQL thật.

```powershell
$env:POSTGRES_MCP_URL = "postgresql://postgres:postgres@localhost:5432/rikkei_logistics_db"
$env:FILESYSTEM_MCP_ROOT = "C:/data/logistics/"
.\gradlew.bat bootRun
```

Chế độ chạy kiểm chứng rồi tự graceful shutdown:

```powershell
.\gradlew.bat bootRun --args="--rikkei.mcp.exit-after-verification=true"
```

## Stdio Pollution

STDIO MCP dành `stdin/stdout` cho các frame JSON-RPC. Nếu MCP server in banner, log Spring, log Hibernate hoặc `System.out.println` lên stdout thì phía client có thể đọc chuỗi đó như JSON-RPC và báo lỗi parse/protocol. Log nghiệp vụ phải đi qua stderr.

`logback-spring.xml` vì vậy chỉ khai báo một `ConsoleAppender` có `<target>System.err</target>`. Banner Spring bị tắt trong `application.yml`. Không dùng `System.out.println` trong source code.

Về mặt kỹ thuật, stdout của JVM client không phải chính stream stdout của subprocess MCP: `StdioClientTransport` tạo pipe riêng cho từng subprocess. Dù vậy, giữ stdout của ứng dụng sạch vẫn đúng yêu cầu vận hành và đặc biệt quan trọng nếu ứng dụng sau này đồng thời đóng vai trò một MCP stdio server. Bản thân hai Node MCP server cũng phải tuân thủ quy tắc này; log khởi động của FileSystem server trong minh chứng được SDK nhận từ **STDERR**, không phải stdout JSON-RPC.

## Crash, timeout và dọn subprocess

### MCP server crash

- Pipe bị đóng/EOF; request đang chờ thất bại và client không còn sử dụng được.
- Nếu crash trong handshake, bean không tạo thành công và Spring dừng khởi tạo context (fail-fast).
- SDK không nên được giả định tự reconnect. Muốn tự phục hồi cần tạo transport/client mới, initialize lại và áp dụng retry có exponential backoff cùng giới hạn số lần thử.
- `McpClientConfig` đóng client ngay trong nhánh `catch` của handshake. Điều này quan trọng vì lúc factory bean thất bại, Spring chưa chắc đã tạo `@PreDestroy` manager.

### MCP server bị treo

- `initializationTimeout` giới hạn giai đoạn khởi tạo transport/handshake.
- `requestTimeout` giới hạn từng JSON-RPC request, bao gồm request initialize trong một số đường gọi SDK. Vì vậy cả hai timeout phải được cấu hình đủ cho lần chạy NPX đầu tiên (có thể cần tải package).
- Hết timeout sinh exception thay vì chờ vô hạn; nhánh lỗi đóng transport và subprocess.

### Graceful shutdown trên Windows

Spring Boot mặc định đăng ký JVM shutdown hook. Khi context đóng, `McpClientLifecycleManager.@PreDestroy` thực hiện:

1. Chụp danh sách `ProcessHandle.current().descendants()` để chỉ quản lý cây tiến trình do JVM này sinh ra.
2. Gọi `closeGracefully()` cho cả hai client.
3. Chờ tối đa 3 giây.
4. Gọi `destroy()`, sau đó `destroyForcibly()` cho đúng các descendant còn sống.

Không dùng `taskkill /IM node.exe`, vì lệnh đó có thể giết Node.js của VS Code hoặc ứng dụng khác. Nếu JVM bị `kill -9`, Windows bị mất điện hoặc JVM crash native thì shutdown hook không thể chạy; môi trường production nên bổ sung Windows Job Object (`KILL_ON_JOB_CLOSE`) hoặc supervisor/service wrapper để Windows tự đóng toàn bộ process tree.

## Minh chứng chạy thực tế

Lệnh kiểm chứng chạy ngày 27/08/2026:

```powershell
java -jar build\libs\Session13_b1-0.0.1-SNAPSHOT.jar `
  --rikkei.mcp.exit-after-verification=true `
  1>evidence\actual-stdout.log `
  2>evidence\actual-stderr.log
```

Kết quả stdout có kích thước **0 byte**, toàn bộ log nằm ở stderr. Trích đoạn log thực tế:

```text
2026-08-27 21:45:58.391 INFO  [main] ...McpClientConfig - Connected successfully to Postgres MCP server
2026-08-27 21:46:02.321 INFO  [main] ...McpClientConfig - Connected successfully to FileSystem MCP server
2026-08-27 21:46:02.327 INFO  [...] ...StdioClientTransport - STDERR Message received: Client does not support MCP Roots, using allowed directories set from server args: [ 'C:\\data\\logistics' ]
2026-08-27 21:46:02.462 INFO  [main] ...McpConnectionVerifier - MCP verification OK - Postgres tools: 1, FileSystem tools: 14
2026-08-27 21:46:02.617 INFO  [main] ...McpClientLifecycleManager - Closed Postgres MCP client gracefully
2026-08-27 21:46:02.730 INFO  [main] ...McpClientLifecycleManager - Closed FileSystem MCP client gracefully
```

Log này chứng minh hai MCP handshake và `tools/list` thành công. Postgres MCP server chỉ mở kết nối database khi tool SQL thực sự được gọi, nên để chứng minh truy vấn database cần một PostgreSQL đang chạy với đúng credential.

## Tài liệu tham khảo

- [Spring AI - MCP Client Boot Starter, gồm cấu hình STDIO trên Windows](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-client-boot-starter-docs.html)
- [MCP Java SDK](https://github.com/modelcontextprotocol/java-sdk)
