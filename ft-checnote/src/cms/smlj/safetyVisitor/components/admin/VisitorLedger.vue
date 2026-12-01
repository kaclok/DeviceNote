<template>
  <el-card>
    <template #header><b>访客台账</b></template>

    <el-form inline size="small" class="filter">
      <el-form-item label="部门">
        <el-select v-model="filters.hostId" placeholder="全部" clearable @change="search" style="width:150px">
          <el-option v-for="h in hosts" :key="h.id" :label="h.name" :value="h.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="filters.status" placeholder="全部" clearable @change="search" style="width:130px">
          <el-option v-for="s in statusOptions" :key="s" :label="s" :value="s" />
        </el-select>
      </el-form-item>
      <el-form-item label="日期">
        <el-date-picker v-model="filters.date" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" @change="search" style="width:150px" />
      </el-form-item>
      <el-form-item label="关键字">
        <el-input v-model="filters.keyword" placeholder="姓名/手机/证件/车牌/编号" clearable @keyup.enter="search" style="width:200px" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
        <el-button type="success" @click="onExport">导出 Excel(CSV)</el-button>
      </el-form-item>
    </el-form>

    <el-table :data="list" border size="small" v-loading="loading">
      <el-table-column prop="code" label="访客编号" width="130" />
      <el-table-column prop="name" label="姓名" width="100" />
      <el-table-column label="部门" width="120">
        <template #default="{ row }">{{ hostName(row.hostId) }}</template>
      </el-table-column>
      <el-table-column label="被访问人" width="100">
        <template #default="{ row }">{{ staffName(row.staffId) }}</template>
      </el-table-column>
      <el-table-column prop="phone" label="手机号" width="120" />
      <el-table-column prop="idCard" label="身份证" width="160" />
      <el-table-column prop="plate" label="车牌" width="100" />
      <el-table-column prop="examScore" label="成绩" width="70" />
      <el-table-column label="通过" width="70">
        <template #default="{ row }">
          <el-tag :type="row.passed ? 'success' : 'info'" size="small">{{ row.passed ? '是' : '否' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-select v-model="row.status" size="small" @change="(v) => changeStatus(row, v)">
            <el-option v-for="s in statusOptions" :key="s" :label="s" :value="s" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" min-width="160" />
      <el-table-column label="操作" width="80" fixed="right">
        <template #default="{ row }">
          <el-button link type="danger" @click="del(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination
        background
        layout="total, sizes, prev, pager, next, jumper"
        :total="total"
        :current-page="page"
        :page-size="pageSize"
        :page-sizes="[10, 20, 50, 100]"
        @current-change="onPageChange"
        @size-change="onSizeChange"
      />
    </div>
  </el-card>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listVisitors, updateVisitor, deleteVisitor, exportVisitors, listHostsAdmin, listStaffAdmin } from '../../api'

const statusOptions = ['PENDING', 'DONE', 'PASSED', 'REJECTED', 'LEFT']
const list = ref([])
const hosts = ref([])
const staff = ref([])
const loading = ref(false)
const filters = reactive({ hostId: '', staffId: '', status: '', date: '', keyword: '' })

// ===== 分页（服务端分页：只取当前页数据） =====
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)

const hostName = (id) => (hosts.value.find((h) => h.id === id) || {}).name || '-'
const staffName = (id) => (staff.value.find((s) => s.id === id) || {}).name || '-'

async function loadHostsStaff() {
  hosts.value = await listHostsAdmin()
  staff.value = await listStaffAdmin()
}

/** 组装查询条件（不含分页参数，导出也复用它） */
function buildParams() {
  const params = {}
  if (filters.hostId) params.hostId = filters.hostId
  if (filters.status) params.status = filters.status
  if (filters.date) params.date = filters.date
  if (filters.keyword) params.keyword = filters.keyword
  return params
}

async function load() {
  loading.value = true
  try {
    const params = {
      ...buildParams(),
      page: page.value,
      pageSize: pageSize.value
    }
    const res = await listVisitors(params)
    list.value = (res && res.list) || []
    total.value = (res && res.total) || 0
    // 兜底：删掉最后一页的最后一条后，当前页可能已越界，自动回退
    if (!list.value.length && total.value > 0 && page.value > 1) {
      const lastPage = Math.max(1, Math.ceil(total.value / pageSize.value))
      if (lastPage < page.value) {
        page.value = lastPage
        loading.value = false
        return load()
      }
    }
  } finally {
    loading.value = false
  }
}

/** 条件变化时回到第一页再查 */
function search() {
  page.value = 1
  load()
}

function onPageChange(p) {
  page.value = p
  load()
}

function onSizeChange(s) {
  pageSize.value = s
  page.value = 1
  load()
}

function reset() {
  filters.hostId = ''
  filters.status = ''
  filters.date = ''
  filters.keyword = ''
  search()
}

async function changeStatus(row, val) {
  try {
    await updateVisitor(row.id, { status: val })
    ElMessage.success('状态已更新')
  } catch (e) {
    ElMessage.error('更新失败')
    load()
  }
}

async function del(row) {
  await ElMessageBox.confirm(`确认删除访客「${row.name}」的记录？`, '提示', { type: 'warning' })
  await deleteVisitor(row.id)
  await load()
}

async function onExport() {
  // 导出取全部符合条件的数据，不受分页限制
  const data = await exportVisitors(buildParams())
  if (!data || !data.length) {
    return ElMessage.warning('无数据可导出')
  }
  const header = ['访客编号', '姓名', '部门', '被访问人', '手机号', '身份证', '车牌', '成绩', '通过', '状态', '创建时间']
  const rows = data.map((v) => [
    v.code, v.name, hostName(v.hostId), staffName(v.staffId), v.phone, v.idCard, v.plate,
    v.examScore, v.passed ? '是' : '否', v.status, v.createTime
  ])
  const csv = [header, ...rows].map((r) => r.map((c) => `"${c == null ? '' : String(c).replace(/"/g, '""')}"`).join(',')).join('\r\n')
  const blob = new Blob(['\uFEFF' + csv], { type: 'text/csv;charset=utf-8;' })
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  a.download = '访客台账_' + new Date().toISOString().slice(0, 10) + '.csv'
  a.click()
  URL.revokeObjectURL(a.href)
}

onMounted(async () => {
  await loadHostsStaff()
  await load()
})
</script>

<style scoped>
.filter {
  margin-bottom: 12px;
}
.pager {
  margin-top: 12px;
  display: flex;
  justify-content: flex-end;
}
</style>
