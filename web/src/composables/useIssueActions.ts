import { ref } from 'vue'
import type { IssueListItem } from '../types'

export type IssueActionVerb = 'accept' | 'submit' | 'approve' | 'reject' | 'close' | 'edit'

/**
 * 动作弹窗状态（列表与详情共用）：
 * accept/submit/approve/reject/close → IssueActionDialog（说明+附件）；edit → IssueEditDialog（详情页）。
 */
export function useIssueActions(reload: () => void) {
  const editVisible = ref(false)
  const editingIssue = ref<IssueListItem | null>(null)
  const actionVisible = ref(false)
  const actionVerb = ref('accept')
  const actionIssue = ref<IssueListItem | null>(null)
  const actionReload = reload

  const handleAction = (verb: IssueActionVerb, row: IssueListItem) => {
    if (verb === 'edit') {
      editingIssue.value = row
      editVisible.value = true
      return
    }
    actionVerb.value = verb
    actionIssue.value = row
    actionVisible.value = true
  }

  return { editVisible, editingIssue, actionVisible, actionVerb, actionIssue, actionReload, handleAction }
}
