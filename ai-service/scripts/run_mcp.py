"""启动 MCP Server（stdio 传输）。

Claude Desktop 通过标准输入输出和它通信，所以：

⚠️ stdout 是协议通道，绝不能往上打印任何东西。
一行 print 就会让客户端解析失败，而且报错信息通常莫名其妙。
所以日志一律走 stderr。

Claude Desktop 的配置（macOS: ~/Library/Application Support/Claude/claude_desktop_config.json，
Windows: %APPDATA%\\Claude\\claude_desktop_config.json）：

{
  "mcpServers": {
    "hmdp": {
      "command": "D:\\\\hmdp-ai-platform\\\\ai-service\\\\.venv\\\\Scripts\\\\python.exe",
      "args": ["D:\\\\hmdp-ai-platform\\\\ai-service\\\\scripts\\\\run_mcp.py"]
    }
  }
}
"""

import os
import sys
from pathlib import Path

APP_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(APP_ROOT))
# pydantic-settings 按当前工作目录找 .env，切过去才读得到配置
os.chdir(APP_ROOT)

from app.core.logging import configure_logging  # noqa: E402
from app.mcp.server import mcp  # noqa: E402

if __name__ == "__main__":
    configure_logging(stream=sys.stderr)
    mcp.run()  # 默认走 stdio