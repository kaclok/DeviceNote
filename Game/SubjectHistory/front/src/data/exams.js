import cfg from './cfg.json'

export const QUICK_YEARS = cfg.filters.years

export const GRADES = cfg.filters.grades

export const SUBJECTS = cfg.filters.subjects

/**
 * 仅用于收集 content 目录下真实 Word 文件的打包访问地址
 * 试卷元数据统一来自 cfg.json 的 papers 配置
 */
const wordModules = import.meta.glob('./content/**/*.{doc,docx,Doc,Docx,DOC,DOCX}', {
  query: '?url',
  import: 'default',
  eager: true
})

const CONTENT_PATH_PREFIX = 'src/data/content/'

function resolveFileUrl(filePath, fileName) {
  const fullPath = `${filePath}/${fileName}`.replace(/\\/g, '/')
  if (!fullPath.startsWith(CONTENT_PATH_PREFIX)) return ''
  const moduleKey = `./content/${fullPath.slice(CONTENT_PATH_PREFIX.length)}`
  return wordModules[moduleKey] || ''
}

/**
 * 根据 cfg.json 中 papers 配置构建试卷列表
 * 目录结构：src/data/content/{省份}/{年份}/{类型}/{学科}/{文件名}
 */
function loadPapersFromConfig() {
  return (cfg.papers || []).map((item) => {
    const title = item.file_name.replace(/\.(doc|docx)$/i, '')
    const isSubPaper = title.includes('副卷')
    const fileUrl = resolveFileUrl(item.file_path, item.file_name)

    if (!fileUrl) {
      console.warn(`[papers] 未找到试卷文件：${item.file_path}/${item.file_name}`)
    }

    return {
      id: item.id,
      title,
      fileName: item.file_name,
      fileUrl,
      fileSize: item.file_size,
      year: item.year,
      province: item.province,
      subject: item.subject,
      grade: item.grade,
      paperLabel: isSubPaper ? cfg.paperList.subPaperLabel : cfg.paperList.wordDocLabel,
      hasAnswer: /解析|答案/.test(title),
      isFeatured: false
    }
  })
}

export const ALL_PAPERS = loadPapersFromConfig()

/**
 * 获取试卷试题列表（仅返回试卷自身携带的真实题目数据）
 */
export function buildSampleQuestions(paper) {
  if (!paper || !Array.isArray(paper.questions)) {
    return []
  }
  return paper.questions
}
