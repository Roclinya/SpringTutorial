# 為什麼拿掉 `@Lock(PESSIMISTIC_WRITE)` 後，排程與 API 都能更新成功

## 結論

當你把 `MemberRepository#findByIdForUpdate` 上的 `@Lock(LockModeType.PESSIMISTIC_WRITE)` 拿掉後，
第一個交易（`triggerSchedulerUpdateMember`）不會在「讀取階段」先拿到資料列的悲觀寫鎖。
所以第二個請求（`updateMember`）不需要等待這把鎖，通常就能直接進來更新成功。

## 你目前程式裡的關鍵點

- 排程觸發：`MemberController#triggerSchedulerUpdateMember` -> `MemberUpdateScheduler#triggerUpdateMemberNow`
- 更新邏輯：`MemberServiceImpl#updateMember`
- 查詢方法：`MemberRepository#findByIdForUpdate`

目前 `findByIdForUpdate` 只剩一般查詢：

```java
@Query("SELECT m FROM Member m WHERE m.id = :id")
Optional<Member> findByIdForUpdate(@Param("id") Long id);
```

> 也就是「名字叫 forUpdate」，但實際上已經不是 pessimistic lock 查詢。

## 為什麼會成功（時間序）

1. 你先呼叫 `triggerSchedulerUpdateMember`。
2. 排程 thread 進 `updateMember(...)`，先做一般 `SELECT`，沒有 `FOR UPDATE` row lock。
3. 排程 thread 即使 `sleep`，也只是 transaction 還沒 commit，**不代表一定已持有會阻塞別人的悲觀讀取鎖**。
4. 你馬上呼叫 `PUT /memberApi/update/{id}`。
5. 第二個 thread 同樣做一般 `SELECT`，可讀取、可修改，並成功 `save`。

## 跟 `@SchedulerLock` 的關係

`@SchedulerLock` 只保護「排程方法本身」避免重複執行，不會阻止外部 REST API 呼叫 `updateMember`。
所以 API 是否能更新，主要還是看 DB row lock（例如 `PESSIMISTIC_WRITE`）有沒有生效。

## 為什麼之前會看到 `PessimisticLockingFailureException`

當 `@Lock(PESSIMISTIC_WRITE)` 存在時，JPA/Hibernate 會走悲觀鎖路徑（常見為 `SELECT ... FOR UPDATE`）。
若另一個 thread 來更新同一筆資料且等待超時，才會走 lock timeout，並被 Spring 轉譯成
`PessimisticLockingFailureException`（或相近 lock 例外）。

## 想要穩定重現「第二個請求更新失敗」可用做法

1. 把 `@Lock(LockModeType.PESSIMISTIC_WRITE)` 加回 `findByIdForUpdate`。
2. 保留 `holdLockMillis`，讓第一個交易持鎖時間夠長。
3. 第二個請求更新同一個 `memberId`，就容易出現 lock timeout/鎖衝突。

## 補充

即使沒有 `PESSIMISTIC_WRITE`，在高併發下仍可能遇到其他問題（例如最後寫入覆蓋）。
只是它不再是典型的「悲觀鎖等待失敗」路徑。

