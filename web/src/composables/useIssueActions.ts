import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { acceptIssue, approveIssue, closeIssue, rejectIssue, submitIssue } from '../api/issue'
import type { IssueListItem } from '../types'

export type IssueActionVerb = 'accept' | 'submit' | 'approve' | 'reject' | 'close' | 'edit'

/** 状态机动作的弹窗与调用逻辑（列表与详情共用）；编辑仅由详情页触发 */
export function useIssueActions(reload: () => void) {
  const editVisible = ref(false)
  const editingIssue = ref<IssueListItem | null>(null)

  const confirmBox = (msg: string, title: string) =>
    ElMessageBox.confirm(msg, title, { type: 'warning' }).then(() => true).catch(() => false)

  const handleAction = async (verb: IssueActionVerb, row: IssueListItem) => {
    try {
      if (verb === 'accept') {
        if (!(await confirmBox(`确认接收「${row.title}」并开始整改？`, '接收'))) return
        await acceptIssue(row.id)
        ElMessage.success('已接收，状态转为整改中')
      } else if (verb === 'submit') {
        const { value } = await ElMessageBox.prompt('整改说明（选填，可描述整改措施与结果）', '提交整改', {
          inputType: 'textarea', inputPlaceholder: '如：已更换损坏部件并复测合格',
        })
        await submitIssue(row.id, value || undefined)
        ElMessage.success('已提交，等待检查人验证')
      } else if (verb === 'approve') {
        if (!(await confirmBox(`验证通过后将关闭「${row.title}」，确认？`, '验证通过'))) return
        await approveIssue(row.id)
        ElMessage.success('验证通过，问题已关闭')
      } else if (verb === 'reject') {
        const { value } = await ElMessageBox.prompt('退回意见（必填），将退回给整改人继续整改', '退回', {
          inputType: 'textarea',
          inputValidator: (v: string) => (v && v.trim() ? true : '退回意见必填'),
        })
        await rejectIssue(row.id, value.trim())
        ElMessage.success('已退回，问题回到整改中')
      } else if (verb === 'close') {
        const { value } = await ElMessageBox.prompt('关单理由（选填）', '直接关单', {
          inputType: 'textarea', inputPlaceholder: '如：重复登记 / 线下已处理',
        })
        await closeIssue(row.id, value || undefined)
        ElMessage.success('已关单')
      } else if (verb === 'edit') {
        editingIssue.value = row
        editVisible.value = true
        return // 编辑弹窗自行处理
      }
      reload()
    } catch {
      // 用户取消或拦截器已提示
    }
  }

  return { editVisible, editingIssue, handleAction }
}
