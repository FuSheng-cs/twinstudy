use std::collections::HashSet;
use std::fmt;
use std::time::Duration;

use serde::de::DeserializeOwned;
use serde::Serialize;

use crate::models::{
    AuthSession, CreatePlanRequest, FinishFocusDto, FocusMode, FocusSessionDto,
    FocusSessionWrapperDto, FocusStateDto, HealthStatus, MeResponse, PlanWrapperDto,
    PlansResponseDto, TodoItem, TogglePlanResponse, UpdatePlanRequest,
};

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ApiError {
    pub status: Option<u16>,
    pub detail: String,
}

impl ApiError {
    pub fn is_unauthorized(&self) -> bool {
        self.status == Some(401)
    }

    pub fn is_conflict(&self) -> bool {
        self.status == Some(409)
    }

    pub fn is_network_or_5xx(&self) -> bool {
        self.status.map_or(true, |code| code >= 500)
    }
}

impl fmt::Display for ApiError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self.status {
            Some(code) => write!(f, "HTTP {code}: {}", self.detail),
            None => write!(f, "{}", self.detail),
        }
    }
}

impl std::error::Error for ApiError {}

#[derive(Clone)]
pub struct ApiClient {
    agent: ureq::Agent,
    base_url: String,
}

impl ApiClient {
    pub fn new(base_url: impl Into<String>) -> Self {
        let agent = ureq::AgentBuilder::new()
            .timeout_connect(Duration::from_secs(5))
            .timeout(Duration::from_secs(12))
            .build();
        Self {
            agent,
            base_url: normalize_base_url(&base_url.into()),
        }
    }

    pub fn base_url(&self) -> &str {
        &self.base_url
    }

    pub fn set_base_url(&mut self, base_url: impl Into<String>) {
        self.base_url = normalize_base_url(&base_url.into());
    }

    fn url(&self, path: &str) -> String {
        format!("{}{}", self.base_url, path)
    }

    fn parse_response<T: DeserializeOwned>(
        result: Result<ureq::Response, ureq::Error>,
    ) -> Result<T, ApiError> {
        let resp = result.map_err(map_ureq_error)?;
        let text = resp.into_string().map_err(|e| ApiError {
            status: None,
            detail: format!("读取响应失败: {e}"),
        })?;
        serde_json::from_str::<T>(&text).map_err(|e| ApiError {
            status: None,
            detail: format!("解析响应 JSON 失败: {e}"),
        })
    }

    fn call_no_body(&self, req: ureq::Request, token: &str) -> Result<(), ApiError> {
        let resp = req
            .set("Authorization", &format!("Bearer {token}"))
            .call()
            .map_err(map_ureq_error)?;
        let _ = resp.into_string();
        Ok(())
    }

    pub fn healthz(&self) -> Result<HealthStatus, ApiError> {
        let res = self.agent.get(&self.url("/healthz")).call();
        Self::parse_response(res)
    }

    pub fn register(
        &self,
        username: &str,
        password: &str,
        display_name: &str,
        avatar_emoji: &str,
        study_goal: &str,
    ) -> Result<AuthSession, ApiError> {
        #[derive(Serialize)]
        struct Body<'a> {
            username: &'a str,
            password: &'a str,
            display_name: &'a str,
            avatar_emoji: &'a str,
            study_goal: &'a str,
        }
        let res = self
            .agent
            .post(&self.url("/api/v1/auth/register"))
            .send_json(serde_json::to_value(Body {
                username: username.trim(),
                password,
                display_name: display_name.trim(),
                avatar_emoji,
                study_goal,
            }).map_err(json_ser_err)?);
        Self::parse_response(res)
    }

    pub fn login(&self, username: &str, password: &str) -> Result<AuthSession, ApiError> {
        #[derive(Serialize)]
        struct Body<'a> {
            username: &'a str,
            password: &'a str,
        }
        let res = self
            .agent
            .post(&self.url("/api/v1/auth/login"))
            .send_json(serde_json::to_value(Body {
                username: username.trim(),
                password,
            }).map_err(json_ser_err)?);
        Self::parse_response(res)
    }

    pub fn logout(&self, token: &str) -> Result<(), ApiError> {
        let req = self.agent.post(&self.url("/api/v1/auth/logout"));
        self.call_no_body(req, token)
    }

    pub fn me(&self, token: &str) -> Result<MeResponse, ApiError> {
        let res = self
            .agent
            .get(&self.url("/api/v1/me"))
            .set("Authorization", &format!("Bearer {token}"))
            .call();
        Self::parse_response(res)
    }

    pub fn list_plans(&self, token: &str, date: Option<&str>) -> Result<PlansResponseDto, ApiError> {
        let mut req = self
            .agent
            .get(&self.url("/api/v1/plans"))
            .set("Authorization", &format!("Bearer {token}"));
        if let Some(d) = date {
            req = req.query("date", d);
        }
        Self::parse_response(req.call())
    }

    pub fn merge_visible_plans(resp: PlansResponseDto) -> Vec<TodoItem> {
        let mut seen = HashSet::new();
        let mut merged = Vec::with_capacity(resp.my_tasks.len() + resp.shared_tasks.len());
        for item in resp.my_tasks.into_iter().chain(resp.shared_tasks.into_iter()) {
            if seen.insert(item.id.clone()) {
                merged.push(item.normalize_flags());
            }
        }
        merged.sort_by(|a, b| {
            a.my_completed
                .cmp(&b.my_completed)
                .then_with(|| {
                    a.created_at
                        .partial_cmp(&b.created_at)
                        .unwrap_or(std::cmp::Ordering::Equal)
                })
                .then_with(|| a.id.cmp(&b.id))
        });
        merged
    }

    pub fn create_plan(
        &self,
        token: &str,
        req_body: &CreatePlanRequest,
        idempotency_key: Option<&str>,
    ) -> Result<TodoItem, ApiError> {
        let mut req = self
            .agent
            .post(&self.url("/api/v1/plans"))
            .set("Authorization", &format!("Bearer {token}"));
        if let Some(key) = idempotency_key {
            req = req.set("Idempotency-Key", key);
        }
        let wrapper: PlanWrapperDto = Self::parse_response(
            req.send_json(serde_json::to_value(req_body).map_err(json_ser_err)?),
        )?;
        Ok(wrapper.task.normalize_flags())
    }

    pub fn update_plan(
        &self,
        token: &str,
        plan_id: &str,
        patch: &UpdatePlanRequest,
    ) -> Result<TodoItem, ApiError> {
        let req = self
            .agent
            .request("PATCH", &self.url(&format!("/api/v1/plans/{plan_id}")))
            .set("Authorization", &format!("Bearer {token}"));
        let wrapper: PlanWrapperDto = Self::parse_response(
            req.send_json(serde_json::to_value(patch).map_err(json_ser_err)?),
        )?;
        Ok(wrapper.task.normalize_flags())
    }

    pub fn toggle_plan(
        &self,
        token: &str,
        plan_id: &str,
        completed: Option<bool>,
    ) -> Result<TogglePlanResponse, ApiError> {
        #[derive(Serialize)]
        struct Body {
            #[serde(skip_serializing_if = "Option::is_none")]
            completed: Option<bool>,
        }
        let res = self
            .agent
            .post(&self.url(&format!("/api/v1/plans/{plan_id}/toggle")))
            .set("Authorization", &format!("Bearer {token}"))
            .send_json(serde_json::to_value(Body { completed }).map_err(json_ser_err)?);
        let mut resp: TogglePlanResponse = Self::parse_response(res)?;
        resp.task = resp.task.normalize_flags();
        Ok(resp)
    }

    pub fn delete_plan(&self, token: &str, plan_id: &str) -> Result<(), ApiError> {
        let req = self
            .agent
            .delete(&self.url(&format!("/api/v1/plans/{plan_id}")));
        self.call_no_body(req, token)
    }

    pub fn focus_state(&self, token: &str) -> Result<FocusStateDto, ApiError> {
        let res = self
            .agent
            .get(&self.url("/api/v1/focus/state"))
            .set("Authorization", &format!("Bearer {token}"))
            .call();
        Self::parse_response(res)
    }

    pub fn focus_start(
        &self,
        token: &str,
        subject: &str,
        mode: FocusMode,
        planned_minutes: i32,
        plan_id: Option<&str>,
    ) -> Result<FocusSessionDto, ApiError> {
        #[derive(Serialize)]
        struct Body<'a> {
            subject: &'a str,
            mode: &'a str,
            planned_minutes: i32,
            plan_id: Option<&'a str>,
        }
        let safe_minutes = if mode == FocusMode::Free {
            0
        } else {
            planned_minutes.clamp(1, 240)
        };
        let res = self
            .agent
            .post(&self.url("/api/v1/focus/start"))
            .set("Authorization", &format!("Bearer {token}"))
            .send_json(
                serde_json::to_value(Body {
                    subject: subject.trim(),
                    mode: mode.as_str(),
                    planned_minutes: safe_minutes,
                    plan_id,
                })
                .map_err(json_ser_err)?,
            );
        let wrapper: FocusSessionWrapperDto = Self::parse_response(res)?;
        Ok(wrapper.session)
    }

    pub fn focus_heartbeat(
        &self,
        token: &str,
        session_id: &str,
        action: &str,
    ) -> Result<FocusSessionDto, ApiError> {
        #[derive(Serialize)]
        struct Body<'a> {
            action: &'a str,
        }
        let res = self
            .agent
            .post(&self.url(&format!("/api/v1/focus/{session_id}/heartbeat")))
            .set("Authorization", &format!("Bearer {token}"))
            .send_json(serde_json::to_value(Body { action }).map_err(json_ser_err)?);
        let wrapper: FocusSessionWrapperDto = Self::parse_response(res)?;
        Ok(wrapper.session)
    }

    pub fn focus_finish(
        &self,
        token: &str,
        session_id: &str,
        note: &str,
    ) -> Result<FinishFocusDto, ApiError> {
        #[derive(Serialize)]
        struct Body<'a> {
            note: &'a str,
        }
        let res = self
            .agent
            .post(&self.url(&format!("/api/v1/focus/{session_id}/finish")))
            .set("Authorization", &format!("Bearer {token}"))
            .send_json(serde_json::to_value(Body { note }).map_err(json_ser_err)?);
        Self::parse_response(res)
    }

    pub fn focus_abandon(
        &self,
        token: &str,
        session_id: &str,
    ) -> Result<FocusSessionDto, ApiError> {
        let res = self
            .agent
            .post(&self.url(&format!("/api/v1/focus/{session_id}/abandon")))
            .set("Authorization", &format!("Bearer {token}"))
            .call();
        let wrapper: FocusSessionWrapperDto = Self::parse_response(res)?;
        Ok(wrapper.session)
    }
}

fn normalize_base_url(raw: &str) -> String {
    raw.trim().trim_end_matches('/').to_string()
}

fn json_ser_err(err: serde_json::Error) -> ApiError {
    ApiError {
        status: None,
        detail: format!("序列化请求失败: {err}"),
    }
}

fn map_ureq_error(err: ureq::Error) -> ApiError {
    match err {
        ureq::Error::Status(status, response) => {
            let body = response.into_string().unwrap_or_default();
            let detail = extract_server_detail(&body)
                .unwrap_or_else(|| format!("请求失败 (HTTP {status})"));
            ApiError {
                status: Some(status),
                detail,
            }
        }
        ureq::Error::Transport(transport) => ApiError {
            status: None,
            detail: format!("网络连接失败: {transport}"),
        },
    }
}

pub fn extract_server_detail(body: &str) -> Option<String> {
    let val: serde_json::Value = serde_json::from_str(body).ok()?;
    val.get("detail")
        .and_then(|d| d.as_str())
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn extract_detail_parses_chinese_server_errors() {
        let json = r#"{"detail":"用户名或密码错误"}"#;
        assert_eq!(
            extract_server_detail(json),
            Some("用户名或密码错误".to_string())
        );
        assert_eq!(extract_server_detail(r#"{"detail":""}"#), None);
        assert_eq!(extract_server_detail("not json"), None);
    }

    #[test]
    fn merge_visible_plans_excludes_partner_and_deduplicates() {
        let item = |id: &str, title: &str, created_at: f64, note: &str| TodoItem {
            id: id.to_string(),
            couple_id: None,
            creator_id: "u1".to_string(),
            scope: "personal".to_string(),
            title: title.to_string(),
            category: "其他".to_string(),
            target_minutes: 25,
            due_date: "2026-12-06".to_string(),
            note: note.to_string(),
            my_completed: false,
            partner_completed: false,
            my_focused_minutes: 0,
            partner_focused_minutes: 0,
            created_at,
            is_local_only: false,
            prefer_free_mode: false,
            timer_mode: "pomodoro".to_string(),
        };
        let resp = PlansResponseDto {
            date: "2026-12-06".to_string(),
            my_tasks: vec![
                item("t2", "二", 20.0, ""),
                item("t1", "一", 10.0, "[free]"),
            ],
            partner_tasks: vec![item("tp", "伴侣任务", 5.0, "")],
            shared_tasks: vec![item("t1", "一", 10.0, "[free]"), item("t3", "三", 15.0, "")],
        };
        let merged = ApiClient::merge_visible_plans(resp);
        let ids: Vec<&str> = merged.iter().map(|t| t.id.as_str()).collect();
        assert_eq!(ids, vec!["t1", "t3", "t2"]);
        assert!(merged[0].prefer_free_mode);
        assert!(!merged[1].prefer_free_mode);
    }

    #[test]
    fn merge_visible_plans_sorts_uncompleted_before_completed() {
        let item = |id: &str, created_at: f64, completed: bool| TodoItem {
            id: id.to_string(),
            couple_id: None,
            creator_id: "u1".to_string(),
            scope: "personal".to_string(),
            title: id.to_string(),
            category: "专业课".to_string(),
            target_minutes: 45,
            due_date: "2026-12-06".to_string(),
            note: String::new(),
            my_completed: completed,
            partner_completed: false,
            my_focused_minutes: 15,
            partner_focused_minutes: 0,
            created_at,
            is_local_only: false,
            prefer_free_mode: false,
            timer_mode: "pomodoro".to_string(),
        };
        let resp = PlansResponseDto {
            date: "2026-12-06".to_string(),
            my_tasks: vec![
                item("done_early", 1.0, true),
                item("todo_late", 30.0, false),
                item("done_tie_b", 5.0, true),
            ],
            partner_tasks: vec![],
            shared_tasks: vec![
                item("todo_early", 10.0, false),
                item("done_tie_a", 5.0, true),
            ],
        };
        let merged = ApiClient::merge_visible_plans(resp);
        let ids: Vec<&str> = merged.iter().map(|t| t.id.as_str()).collect();
        assert_eq!(
            ids,
            vec![
                "todo_early",
                "todo_late",
                "done_early",
                "done_tie_a",
                "done_tie_b"
            ]
        );
    }

    #[test]
    fn v26_dto_deserialization_is_backward_compatible() {
        // Legacy TodoItem payload without focused minutes fields defaults to 0
        let legacy_todo: TodoItem = serde_json::from_str(
            r#"{"id":"p1","title":"旧计划","target_minutes":25,"my_completed":false}"#,
        )
        .expect("legacy todo should deserialize");
        assert_eq!(legacy_todo.my_focused_minutes, 0);
        assert_eq!(legacy_todo.partner_focused_minutes, 0);

        // v2.6.0 TodoItem payload with focused minutes
        let v26_todo: TodoItem = serde_json::from_str(
            r#"{"id":"p2","title":"新计划","target_minutes":45,"my_focused_minutes":25,"partner_focused_minutes":10}"#,
        )
        .expect("v26 todo should deserialize");
        assert_eq!(v26_todo.my_focused_minutes, 25);
        assert_eq!(v26_todo.partner_focused_minutes, 10);

        // Legacy FinishFocusDto without linked_plan defaults to None
        let legacy_finish: FinishFocusDto = serde_json::from_str(
            r#"{"session":{"id":"s1","subject":"高数","mode":"pomodoro","status":"completed"}}"#,
        )
        .expect("legacy finish dto should deserialize");
        assert!(legacy_finish.linked_plan.is_none());

        // v2.6.0 FinishFocusDto with linked_plan
        let v26_finish: FinishFocusDto = serde_json::from_str(
            r#"{"session":{"id":"s2","subject":"高数","mode":"pomodoro","status":"completed"},"linked_plan":{"id":"p2","title":"新计划","scope":"personal","timer_mode":"pomodoro","target_minutes":45,"my_completed":false,"my_focused_minutes":30}}"#,
        )
        .expect("v26 finish dto should deserialize");
        let lp = v26_finish.linked_plan.expect("linked_plan should be Some");
        assert_eq!(lp.id, "p2");
        assert_eq!(lp.title, "新计划");
        assert_eq!(lp.scope, "personal");
        assert_eq!(lp.timer_mode, "pomodoro");
        assert_eq!(lp.target_minutes, 45);
        assert!(!lp.my_completed);
        assert_eq!(lp.my_focused_minutes, 30);
    }
}
