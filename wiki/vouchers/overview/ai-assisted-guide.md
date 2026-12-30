# AI-assisted guide

Connect your AI assistant to the Vouchers wiki through GitBook’s Model Context Protocol (MCP) server. Your assistant can then look up settings, check examples, and link you to the pages it used.

## Connect your assistant

1. Open any page in the [Vouchers wiki](https://fishingnetstudios.gitbook.io/vouchers/).
2. Click the arrow next to **Copy** at the top of the page and select **Connect with MCP**.
3. Follow the setup instructions for your AI assistant. If your client asks for a remote MCP server URL, paste `https://fishingnetstudios.gitbook.io/vouchers/~gitbook/mcp` into its MCP settings.

![The Copy menu with Connect with MCP as the last option](../.gitbook/assets/connect-with-mcp.png)

To test the connection, ask your assistant to find the Vouchers requirements and link to the page it used. If it can’t access the wiki, see [GitBook’s MCP troubleshooting guide](https://gitbook.com/docs/ai-for-your-readers/mcp-servers-for-published-docs).

## Give your assistant a starting prompt

Paste this prompt into a new chat. Replace the last line with your goal, or leave it as written for a general introduction.

```text
Use the Vouchers GitBook MCP server to learn about the Vouchers Minecraft plugin.
Start with the introduction and features, then read the pages relevant to my goal.
Explain how vouchers are defined, given to players, and redeemed for rewards.

Check commands, permissions, and configuration keys against the wiki.
If my server or plugin version matters, ask me for it.
If you suggest YAML, name the file it belongs in and show a minimal example.
Link to the pages you used. If you can’t access the wiki or verify a detail,
tell me what’s missing instead of guessing.

My goal is to understand the basics and test my first voucher.
```
