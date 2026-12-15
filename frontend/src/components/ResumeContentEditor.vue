<script setup lang="ts">
import DutyListEditor from "@/components/DutyListEditor.vue";
import StringListEditor from "@/components/StringListEditor.vue";
import type { ResumeContent, ResumeProject } from "@/api/types";

const model = defineModel<ResumeContent>({ required: true });

function newProject(): ResumeProject {
  return {
    name: "",
    role: "",
    period: "",
    techStack: [],
    duties: [],
    achievements: [],
  };
}

function addProject(): void {
  model.value.projects.push(newProject());
}

function removeProject(index: number): void {
  model.value.projects.splice(index, 1);
}

function addAchievement(project: ResumeProject): void {
  project.achievements.push({ metric: "", evidence: "" });
}

function removeAchievement(project: ResumeProject, index: number): void {
  project.achievements.splice(index, 1);
}

function addWorkExperience(type: "FULL_TIME" | "INTERNSHIP"): void {
  model.value.workExperiences.push({
    company: "",
    position: "",
    startDate: "",
    endDate: "",
    type,
    description: "",
  });
}

function removeWorkExperience(index: number): void {
  model.value.workExperiences.splice(index, 1);
}

function addEducation(): void {
  model.value.educations.push({ school: "", major: "", period: "", degree: "" });
}

function removeEducation(index: number): void {
  model.value.educations.splice(index, 1);
}

function addCertificate(): void {
  model.value.certificates.push({ name: "", date: "", description: "" });
}

function removeCertificate(index: number): void {
  model.value.certificates.splice(index, 1);
}

function addFollowup(): void {
  model.value.followupCandidates.push({ statement: "", reason: "" });
}

function removeFollowup(index: number): void {
  model.value.followupCandidates.splice(index, 1);
}
</script>

<template>
  <div class="content-editor stack">
    <section class="editor-block">
      <h3>基本信息</h3>
      <p class="muted hint">与求职相关的基本信息，会作为面试时的上下文。</p>
      <div class="grid-3">
        <div class="field">
          <label>姓名</label>
          <input v-model="model.name" class="input" placeholder="例如：张三" />
        </div>
        <div class="field">
          <label>手机号</label>
          <input v-model="model.phone" class="input" placeholder="例如：13800138000" />
        </div>
        <div class="field">
          <label>邮箱</label>
          <input v-model="model.email" class="input" placeholder="例如：you@example.com" />
        </div>
      </div>
      <div class="grid-2">
        <div class="field">
          <label>出生日期</label>
          <input v-model="model.birthDate" class="input" placeholder="YYYY-MM-DD 或 YYYY-MM" />
        </div>
        <div class="field">
          <label>居住地</label>
          <input v-model="model.location" class="input" placeholder="例如：福建厦门" />
        </div>
      </div>
    </section>

    <section class="editor-block">
      <div class="block-head">
        <h3>教育经历</h3>
        <button class="btn" type="button" @click="addEducation">添加教育经历</button>
      </div>
      <article v-for="(item, index) in model.educations" :key="index" class="sub-card">
        <div class="grid-2">
          <div class="field">
            <label>学校</label>
            <input v-model="item.school" class="input" />
          </div>
          <div class="field">
            <label>专业</label>
            <input v-model="item.major" class="input" />
          </div>
        </div>
        <div class="grid-2">
          <div class="field">
            <label>时间</label>
            <input v-model="item.period" class="input" placeholder="例如：2023.09 - 2027.06" />
          </div>
          <div class="field">
            <label>学历</label>
            <input v-model="item.degree" class="input" placeholder="例如：本科" />
          </div>
        </div>
        <button class="btn btn-ghost" type="button" @click="removeEducation(index)">删除这段教育</button>
      </article>
    </section>

    <section class="editor-block">
      <div class="block-head">
        <h3>工作 / 实习经历</h3>
        <div class="row">
          <button class="btn" type="button" @click="addWorkExperience('FULL_TIME')">添加工作</button>
          <button class="btn" type="button" @click="addWorkExperience('INTERNSHIP')">添加实习</button>
        </div>
      </div>
      <article v-for="(item, index) in model.workExperiences" :key="index" class="sub-card">
        <div class="grid-3">
          <div class="field">
            <label>公司</label>
            <input v-model="item.company" class="input" />
          </div>
          <div class="field">
            <label>岗位</label>
            <input v-model="item.position" class="input" />
          </div>
          <div class="field">
            <label>类型</label>
            <select v-model="item.type" class="input">
              <option value="FULL_TIME">正式工作</option>
              <option value="INTERNSHIP">实习</option>
            </select>
          </div>
        </div>
        <div class="grid-2">
          <div class="field">
            <label>开始时间</label>
            <input v-model="item.startDate" class="input" placeholder="YYYY-MM" />
          </div>
          <div class="field">
            <label>结束时间</label>
            <input v-model="item.endDate" class="input" placeholder="YYYY-MM 或 至今" />
          </div>
        </div>
        <div class="field">
          <label>描述</label>
          <textarea
            v-model="item.description"
            class="input"
            rows="3"
            placeholder="这段工作或实习做了什么，多条内容可换行"
          ></textarea>
        </div>
        <button class="btn btn-ghost" type="button" @click="removeWorkExperience(index)">删除这段经历</button>
      </article>
    </section>

    <section class="editor-block">
      <div class="block-head">
        <h3>项目经历</h3>
        <button class="btn" type="button" @click="addProject">添加项目</button>
      </div>
      <p v-if="model.projects.length === 0" class="muted hint">还没有项目，点「添加项目」开始填写。</p>

      <article v-for="(project, index) in model.projects" :key="index" class="sub-card">
        <div class="sub-head">
          <strong>项目 {{ index + 1 }}</strong>
          <button class="btn btn-ghost" type="button" @click="removeProject(index)">删除</button>
        </div>

        <div class="grid-2">
          <div class="field">
            <label>项目名称</label>
            <input v-model="project.name" class="input" placeholder="例如：订单中心重构" />
          </div>
          <div class="field">
            <label>角色</label>
            <input v-model="project.role" class="input" placeholder="例如：后端负责人" />
          </div>
        </div>

        <div class="field">
          <label>时间</label>
          <input v-model="project.period" class="input" placeholder="例如：2025.03 - 2025.09" />
        </div>

        <div class="field">
          <label>技术栈</label>
          <StringListEditor
            v-model="project.techStack"
            placeholder="例如：MySQL"
            add-label="添加技术"
          />
        </div>

        <div class="field">
          <label>个人职责</label>
          <DutyListEditor
            v-model="project.duties"
          />
        </div>

        <div class="field">
          <div class="sub-head">
            <label>量化成果</label>
            <button class="btn btn-ghost" type="button" @click="addAchievement(project)">添加成果</button>
          </div>
          <p class="muted hint">「原文佐证」用于对照简历原文，避免写出自己讲不出的数字。</p>
          <div v-for="(achievement, aIndex) in project.achievements" :key="aIndex" class="achievement-row">
            <input
              v-model="achievement.metric"
              class="input"
              placeholder="指标，例如：接口 P99 从 800ms 降到 120ms"
            />
            <input v-model="achievement.evidence" class="input" placeholder="原文佐证（可选）" />
            <button class="btn btn-ghost" type="button" @click="removeAchievement(project, aIndex)">×</button>
          </div>
        </div>
      </article>
    </section>

    <section class="editor-block">
      <h3>技能</h3>
      <StringListEditor v-model="model.skills" placeholder="例如：Spring Boot" add-label="添加技能" />
    </section>

    <section class="editor-block">
      <div class="block-head">
        <h3>证书与奖项</h3>
        <button class="btn" type="button" @click="addCertificate">添加证书 / 奖项</button>
      </div>
      <article v-for="(item, index) in model.certificates" :key="index" class="sub-card">
        <div class="grid-3">
          <div class="field">
            <label>证书 / 奖项名称</label>
            <input v-model="item.name" class="input" placeholder="例如：第十五届蓝桥杯省赛二等奖" />
          </div>
          <div class="field">
            <label>获得时间</label>
            <input v-model="item.date" class="input" placeholder="例如：2024年" />
          </div>
          <div class="field">
            <label>说明</label>
            <input v-model="item.description" class="input" placeholder="等级、颁发机构等（可选）" />
          </div>
        </div>
        <button class="btn btn-ghost" type="button" @click="removeCertificate(index)">删除这条记录</button>
      </article>
    </section>

    <section class="editor-block">
      <h3>个人概要</h3>
      <p class="muted hint">一两句话概括你的方向、年限和擅长领域。</p>
      <textarea
        v-model="model.summary"
        class="input"
        rows="3"
        placeholder="例如：3 年 Java 后端经验，专注高并发电商与订单系统"
      ></textarea>
    </section>

    <section class="editor-block">
      <div class="block-head">
        <h3>可能被追问的表述</h3>
        <button class="btn" type="button" @click="addFollowup">添加一条</button>
      </div>
      <p class="muted hint">写下面试官可能追问、而你还没准备好回答的说法，后续生成面试计划时会重点参考。</p>
      <div v-for="(item, index) in model.followupCandidates" :key="index" class="followup-row">
        <input v-model="item.statement" class="input" placeholder="简历中的表述" />
        <input v-model="item.reason" class="input" placeholder="可能的风险，例如：缺少压测口径" />
        <button class="btn btn-ghost" type="button" @click="removeFollowup(index)">×</button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.editor-block {
  border-bottom: 1px solid var(--color-border);
  padding-bottom: 20px;
}

.editor-block:last-child {
  border-bottom: none;
}

.block-head,
.sub-head {
  align-items: center;
  display: flex;
  gap: 12px;
  justify-content: space-between;
}

h3 {
  font-size: 15px;
  margin: 0;
}

.hint {
  font-size: 12px;
  margin: 4px 0 10px;
}

.sub-card {
  background: var(--color-surface-subtle, #f8fafc);
  border: 1px solid var(--color-border);
  border-radius: 10px;
  margin-top: 12px;
  padding: 16px;
}

.sub-card .field {
  margin-top: 10px;
}

.grid-2 {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.grid-3 {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.achievement-row,
.followup-row {
  align-items: center;
  display: flex;
  gap: 8px;
  margin-top: 8px;
}

.btn-ghost {
  color: var(--color-muted);
  padding: 6px 10px;
}

@media (max-width: 640px) {
  .grid-2,
  .grid-3 {
    grid-template-columns: 1fr;
  }

  .achievement-row,
  .followup-row {
    align-items: stretch;
    flex-direction: column;
  }
}
</style>
