import { ref } from 'vue'
import type { IssueListItem } from '../types'

export type IssueActionVerb = 'accept' | 'submit' | 'approve' | 'reject' | 'close' | 'edit'

/** IssueActionDialog 处理的动作（edit 走 IssueEditDialog） */
export type ActionDialogVerb = Exclude<IssueActionVerb, 'edit'>

/**
 * 动作弹窗状态（列表与详情共用）：
 * accept/submit/approve/reject/close → IssueActionDialog（说明+附件）；edit → IssueEditDialog（详情页）。
 */
export function useIssueActions() {
  const editVisible = ref(false)
  const actionVisible = ref(false)
  const actionVerb = ref<ActionDialogVerb>('accept')
  const actionIssue = ref<IssueListItem | null>(null)

  const handleAction = (verb: IssueActionVerb, row: IssueListItem) => {
    if (verb === 'edit') {
      editVisible.value = true
      return
    }
    actionVerb.value = verb
    actionIssue.value = row
    actionVisible.value = true
  }

  return { editVisible, actionVisible, actionVerb, actionIssue, handleAction }
}
