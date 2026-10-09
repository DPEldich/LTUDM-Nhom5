package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;

/**
 * Base abstract node for strictly parsed JSON abstract syntax tree (AST).
 */
public abstract class StrictElement {

    public boolean isObject() {
        return this instanceof StrictObject;
    }

    public boolean isArray() {
        return this instanceof StrictArray;
    }

    public boolean isPrimitive() {
        return this instanceof StrictPrimitive;
    }

    public boolean isNull() {
        return this instanceof StrictNull;
    }

    public StrictObject asObject(String fieldName) throws ProtocolSyntaxException {
        if (this instanceof StrictObject obj) {
            return obj;
        }
        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                "Trường '" + fieldName + "' phải là đối tượng JSON (Object), nhưng nhận được kiểu: " + getClass().getSimpleName());
    }

    public StrictArray asArray(String fieldName) throws ProtocolSyntaxException {
        if (this instanceof StrictArray arr) {
            return arr;
        }
        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                "Trường '" + fieldName + "' phải là mảng JSON (Array), nhưng nhận được kiểu: " + getClass().getSimpleName());
    }

    public StrictPrimitive asPrimitive(String fieldName) throws ProtocolSyntaxException {
        if (this instanceof StrictPrimitive prim) {
            return prim;
        }
        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                "Trường '" + fieldName + "' phải là giá trị nguyên thủy (Primitive), nhưng nhận được kiểu: " + getClass().getSimpleName());
    }
}
