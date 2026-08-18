<template>
  <div class="atts">
    <template v-for="att in attachments" :key="att.id">
      <!-- 图片：缩略图 + 点击大图预览（blob 拉取，带鉴权头） -->
      <el-image v-if="isImage(att)" :src="blobUrls[att.id]" :preview-src-list="[blobUrls[att.id]]"
                fit="cover" class="thumb" :preview-teleported="true" loading="lazy">
        <template #error>
          <div class="thumb thumb-err">{{ att.originalName.slice(0, 6) }}</div>
        </template>
      </el-image>
      <!-- 非图片：下载链接 -->
      <el-link v-else type="primary" class="file" @click="download(att)">
        📄 {{ att.originalName }}（{{ formatSize(att.fileSize) }}）
      </el-link>
    </template>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { fetchAttachmentBlob } from '../api/issue'
import type { AttachmentItem } from '../types'

const props = defineProps<{ attachments: AttachmentItem[] }>()

const isImage = (a: AttachmentItem) => !!a.contentType && a.contentType.startsWith('image/')

const blobUrls = ref<Record<number, string>>({})
const blobs = new Map<number, Blob>()

const loadImages = async () => {
  for (const att of props.attachments) {
    if (isImage(att) && !blobUrls.value[att.id]) {
      try {
        const blob = await fetchAttachmentBlob(att.id)
        blobs.set(att.id, blob)
        blobUrls.value[att.id] = URL.createObjectURL(blob)
      } catch {
        // 拦截器已提示
      }
    }
  }
}

const download = async (att: AttachmentItem) => {
  try {
    let blob = blobs.get(att.id)
    if (!blob) {
      blob = await fetchAttachmentBlob(att.id)
      blobs.set(att.id, blob)
    }
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = att.originalName
    a.click()
    URL.revokeObjectURL(url)
  } catch {
    // 拦截器已提示
  }
}

const formatSize = (bytes: number) => {
  if (bytes < 1024) return bytes + 'B'
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + 'KB'
  return (bytes / 1024 / 1024).toFixed(1) + 'MB'
}

watch(() => props.attachments, loadImages, { immediate: true })

onBeforeUnmount(() => {
  Object.values(blobUrls.value).forEach(URL.revokeObjectURL)
})
</script>

<style scoped>
.atts {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.thumb {
  width: 60px;
  height: 60px;
  border-radius: 4px;
  border: 1px solid var(--el-border-color-lighter);
}
.thumb-err {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
}
.file {
  font-size: 13px;
}
</style>
