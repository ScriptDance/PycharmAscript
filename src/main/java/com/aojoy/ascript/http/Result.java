package com.aojoy.ascript.http;

public class Result<T> {

    public static int SUCCESS =1;
    public static int FAILED =0;

    private int code;
    private String message;
    private T data;


    public int getCode() {
        return code;
    }

    public void setCode(int code) {
        this.code = code;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }


    public static Result<String> withOK(){
        Result<String> res = new Result<>();
        res.setCode(SUCCESS);
        return res;
    }

    public static Result<String> error(String errorMsg){
        Result<String> res = new Result<>();
        res.setCode(FAILED);
        res.setMessage(errorMsg);
        return res;
    }
}
