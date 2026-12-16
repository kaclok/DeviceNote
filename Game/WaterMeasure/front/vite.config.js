import { defineConfig } from "vite";
import vue from "@vitejs/plugin-vue";
import { fileURLToPath, URL } from "node:url";
import fs from "node:fs";
import path from "node:path";

/**
 * 本地存档接口（dev 专用）：把 records（每关通关步数）与 progress（上次尝试的关卡）
 * 落到 records/water_puzzle_records.json，方便直接查看/修改数据。
 */
function localStatePlugin() {
  const stateFile = path.resolve(
    process.cwd(),
    "records/water_puzzle_records.json"
  );

  function ensureFile() {
    fs.mkdirSync(path.dirname(stateFile), { recursive: true });
    if (!fs.existsSync(stateFile)) {
      fs.writeFileSync(
        stateFile,
        JSON.stringify({ updatedAt: "", records: {}, progress: {} }, null, 2),
        "utf-8"
      );
    }
  }

  function readState() {
    ensureFile();
    try {
      return JSON.parse(fs.readFileSync(stateFile, "utf-8"));
    } catch (e) {
      return { records: {}, progress: {} };
    }
  }

  return {
    name: "water-measure-local-state",
    configureServer(server) {
      ensureFile();
      server.middlewares.use("/api/records", (req, res) => {
        res.setHeader("Content-Type", "application/json; charset=utf-8");

        if (req.method === "GET") {
          res.end(JSON.stringify(readState()));
          return;
        }

        if (req.method !== "POST") {
          res.statusCode = 405;
          res.end(JSON.stringify({ ok: false }));
          return;
        }

        let body = "";
        req.on("data", (chunk) => {
          body += chunk;
        });
        req.on("end", () => {
          try {
            const incoming = JSON.parse(body || "{}");
            const prev = readState();
            const next = {
              updatedAt: new Date().toISOString(),
              records: incoming.records ?? prev.records ?? {},
              progress: incoming.progress ?? prev.progress ?? {},
            };
            fs.writeFileSync(stateFile, JSON.stringify(next, null, 2), "utf-8");
            res.end(JSON.stringify({ ok: true, ...next }));
          } catch (e) {
            res.statusCode = 400;
            res.end(JSON.stringify({ ok: false, error: e.message }));
          }
        });
      });
    },
  };
}

export default defineConfig({
  base: "/watermeasure/",
  plugins: [vue(), localStatePlugin()],
  resolve: {
    alias: {
      "@": fileURLToPath(new URL("./src", import.meta.url)),
    },
  },
  server: {
    port: 5174,
    open: true,
  },
});
