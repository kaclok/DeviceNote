import { defineConfig } from "vite";
import vue from "@vitejs/plugin-vue";
import { fileURLToPath, URL } from "node:url";

export default defineConfig({
  base: "/subject/",
  plugins: [vue()],
  assetsInclude: [
    "**/*.doc",
    "**/*.docx",
    "**/*.Doc",
    "**/*.Docx",
    "**/*.DOC",
    "**/*.DOCX",
  ],
  resolve: {
    alias: {
      "@": fileURLToPath(new URL("./src", import.meta.url)),
    },
  },
  server: {
    port: 5176,
    open: true,
  },
  build: {
    rollupOptions: {
      output: {
        manualChunks: {
          vue: ["vue"],
          "element-plus": ["element-plus", "@element-plus/icons-vue"],
        },
      },
    },
  },
});
